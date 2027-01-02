/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2026 adorsys GmbH & Co. KG @ https://adorsys.com
 * ---
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ---license-end
 */

package de.adorsys.keycloak.config.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.oauth2.sdk.AuthorizationCodeGrant;
import com.nimbusds.oauth2.sdk.ResponseType;
import com.nimbusds.oauth2.sdk.Scope;
import com.nimbusds.oauth2.sdk.TokenRequest;
import com.nimbusds.oauth2.sdk.TokenResponse;
import com.nimbusds.oauth2.sdk.http.HTTPRequest;
import com.nimbusds.oauth2.sdk.id.ClientID;
import com.nimbusds.oauth2.sdk.id.Issuer;
import com.nimbusds.oauth2.sdk.id.State;
import com.nimbusds.oauth2.sdk.pkce.CodeChallengeMethod;
import com.nimbusds.oauth2.sdk.pkce.CodeVerifier;
import com.nimbusds.openid.connect.sdk.AuthenticationRequest;
import com.nimbusds.openid.connect.sdk.AuthenticationResponse;
import com.nimbusds.openid.connect.sdk.AuthenticationResponseParser;
import com.nimbusds.openid.connect.sdk.Nonce;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponse;
import com.nimbusds.openid.connect.sdk.OIDCTokenResponseParser;
import com.nimbusds.openid.connect.sdk.claims.IDTokenClaimsSet;
import com.nimbusds.openid.connect.sdk.op.OIDCProviderMetadata;
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator;
import com.sun.net.httpserver.HttpServer;
import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.AuthenticationFlowRepresentation;
import org.keycloak.representations.idm.ClientRepresentation;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;

/**
 * Signs in through an imported client and browser flow, as an application with a browser does: discovery, the login
 * pages, the redirect to the application and the exchange of the code with PKCE.
 *
 * <p>The imported flow asks for the username and the password on two pages. The built-in flow has both on one page, so
 * the test can see which flow is used.
 *
 * <p>Codes, cookies and tokens do not belong in a build log, so the assertions only compare names and statuses.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ImportedBrowserLoginIT extends AbstractImportIT {
    private static final String REALM_NAME = "imported-browser-login";
    private static final String CLIENT = "web-app";
    private static final String USERNAME = "browser-user";
    private static final String FLOW = "two page login";
    private static final Pattern FORM_ACTION = Pattern.compile("<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"");
    private static final int TIMEOUT_MILLIS = 30_000;

    @TempDir
    Path directory;

    private final String password = UUID.randomUUID().toString();
    private final BlockingQueue<URI> callbacks = new LinkedBlockingQueue<>();
    private HttpServer application;

    @BeforeEach
    void startApplication() throws IOException {
        application = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        application.createContext("/", exchange -> {
            callbacks.add(exchange.getRequestURI());
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        application.start();
    }

    @AfterEach
    void stopApplicationAndRemoveRealm() {
        application.stop(0);
        realm().remove();
    }

    @Test
    void shouldSignInThroughTheImportedClientAndFlow() throws Exception {
        URI first = redirectUri("/first-callback");
        URI second = redirectUri("/second-callback");

        runImport(first);
        checkClient(first);
        signIn(first);

        runImport(second);
        checkClient(second);
        checkRefused(first);
        signIn(second);

        runImport(second, "--import.cache.enabled=false");
        checkClient(second);
        signIn(second);
    }

    private void checkClient(URI redirectUri) {
        List<ClientRepresentation> clients = realm().clients().findByClientId(CLIENT);
        assertThat("number of clients", clients.size(), is(1));
        assertThat("redirect URIs", clients.get(0).getRedirectUris(), contains(redirectUri.toString()));
        List<String> flows = realm().flows().getFlows().stream()
                .filter(flow -> FLOW.equals(flow.getAlias())).map(AuthenticationFlowRepresentation::getId).toList();
        assertThat("imported flow in the client", flows,
                contains(clients.get(0).getAuthenticationFlowBindingOverrides().get("browser")));
    }

    private void signIn(URI redirectUri) throws Exception {
        OIDCProviderMetadata provider = discover();
        State state = new State();
        Nonce nonce = new Nonce();
        CodeVerifier verifier = new CodeVerifier();
        HttpClient browser = newBrowser();

        HttpResponse<String> page = browser.send(
                get(authenticationRequest(provider, redirectUri, state, nonce, verifier)), HttpResponse.BodyHandlers.ofString());
        checkPage("first page", page, true, false);
        page = browser.send(form(page, "username", USERNAME), HttpResponse.BodyHandlers.ofString());
        checkPage("second page", page, false, true);
        page = browser.send(form(page, "password", password), HttpResponse.BodyHandlers.ofString());
        assertThat("status of the application after the login", page.statusCode(), is(204));

        URI callback = callbacks.poll(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        assertThat("application is called", callback != null, is(true));
        assertThat("application is called once", callbacks.isEmpty(), is(true));
        assertThat("path of the callback", callback.getPath(), is(redirectUri.getPath()));
        AuthenticationResponse response = AuthenticationResponseParser.parse(redirectUri.resolve(callback));
        assertThat("login is successful", response.indicatesSuccess(), is(true));
        assertThat("state is the same", state.equals(response.getState()), is(true));

        ClientID clientId = new ClientID(CLIENT);
        HTTPRequest request = new TokenRequest.Builder(provider.getTokenEndpointURI(), clientId, new AuthorizationCodeGrant(
                response.toSuccessResponse().getAuthorizationCode(), redirectUri, verifier)).build().toHTTPRequest();
        request.setConnectTimeout(TIMEOUT_MILLIS);
        request.setReadTimeout(TIMEOUT_MILLIS);
        TokenResponse tokens = OIDCTokenResponseParser.parse(request.send());
        assertThat("code is accepted", tokens.indicatesSuccess(), is(true));

        // checks the signature, issuer, audience, lifetime and nonce
        IDTokenClaimsSet claims = new IDTokenValidator(
                provider.getIssuer(), clientId, JWSAlgorithm.RS256, provider.getJWKSetURI().toURL())
                .validate(((OIDCTokenResponse) tokens.toSuccessResponse()).getOIDCTokens().getIDToken(), nonce);
        assertThat("user in the ID token", claims.getSubject().getValue(),
                is(realm().users().search(USERNAME, true).get(0).getId()));
    }

    private void checkRefused(URI redirectUri) throws Exception {
        HttpResponse<String> page = newBrowser().send(
                get(authenticationRequest(discover(), redirectUri, new State(), new Nonce(), new CodeVerifier())),
                HttpResponse.BodyHandlers.ofString());
        assertThat("status with the old redirect URI", page.statusCode(), is(400));
        assertThat("calls of the old redirect URI", callbacks.size(), is(0));
    }

    private static OIDCProviderMetadata discover() throws Exception {
        Issuer issuer = new Issuer(System.getProperty("keycloak.url").replaceAll("/+$", "") + "/realms/" + REALM_NAME);
        // fails when the issuer in the response is another one
        return OIDCProviderMetadata.resolve(issuer, TIMEOUT_MILLIS, TIMEOUT_MILLIS);
    }

    private static URI authenticationRequest(
            OIDCProviderMetadata provider, URI redirectUri, State state, Nonce nonce, CodeVerifier verifier) {
        return new AuthenticationRequest.Builder(ResponseType.CODE, new Scope("openid"), new ClientID(CLIENT), redirectUri)
                .endpointURI(provider.getAuthorizationEndpointURI())
                .state(state)
                .nonce(nonce)
                .codeChallenge(verifier, CodeChallengeMethod.S256)
                .build().toURI();
    }

    private static void checkPage(String name, HttpResponse<String> page, boolean username, boolean password) {
        assertThat("status of the " + name, page.statusCode(), is(200));
        assertThat("username field on the " + name, page.body().contains("name=\"username\""), is(username));
        assertThat("password field on the " + name, page.body().contains("name=\"password\""), is(password));
    }

    private static HttpRequest get(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofMillis(TIMEOUT_MILLIS)).build();
    }

    /** Fills in one field of the login form on the page. */
    private static HttpRequest form(HttpResponse<String> page, String field, String value) {
        Matcher action = FORM_ACTION.matcher(page.body());
        assertThat("page has a login form", action.find(), is(true));
        return HttpRequest.newBuilder(page.uri().resolve(action.group(1).replace("&amp;", "&")))
                .timeout(Duration.ofMillis(TIMEOUT_MILLIS))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(field + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8)))
                .build();
    }

    /** A client with its own cookies, so each one is a new session. */
    private static HttpClient newBrowser() {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL) {
            @Override
            public void put(URI uri, Map<String, List<String>> headers) throws IOException {
                super.put(uri, headers);
                // the test server has no HTTPS. Browsers send secure cookies to localhost anyway, Java does not
                getCookieStore().getCookies().forEach(cookie -> cookie.setSecure(false));
            }
        };
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(TIMEOUT_MILLIS))
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    private URI redirectUri(String path) {
        return URI.create("http://127.0.0.1:" + application.getAddress().getPort() + path);
    }

    private void runImport(URI redirectUri, String... options) throws IOException, InterruptedException {
        Path file = directory.resolve("realm.json");
        new ObjectMapper().writeValue(file.toFile(), realmFile(redirectUri));
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file);
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("import finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        assertThat(Files.readString(output), process.exitValue(), is(0));
    }

    private Map<String, Object> realmFile(URI redirectUri) {
        return Map.of(
                "enabled", true,
                "realm", REALM_NAME,
                "authenticationFlows", List.of(Map.of(
                        "alias", FLOW,
                        "providerId", "basic-flow",
                        "topLevel", true,
                        "builtIn", false,
                        "authenticationExecutions", List.of(
                                execution("auth-username-form", 10), execution("auth-password-form", 20)))),
                "clients", List.of(Map.of(
                        "clientId", CLIENT,
                        "publicClient", true,
                        "standardFlowEnabled", true,
                        "redirectUris", List.of(redirectUri.toString()),
                        "attributes", Map.of("pkce.code.challenge.method", "S256"),
                        "authenticationFlowBindingOverrides", Map.of("browser", FLOW))),
                "users", List.of(Map.of(
                        "username", USERNAME,
                        "email", USERNAME + "@example.com",
                        "firstName", "Browser",
                        "lastName", "Login",
                        "enabled", true,
                        "credentials", List.of(Map.of("type", "password", "value", password)))));
    }

    private static Map<String, Object> execution(String authenticator, int priority) {
        return Map.of(
                "authenticator", authenticator,
                "requirement", "REQUIRED",
                "priority", priority,
                "userSetupAllowed", false,
                "authenticatorFlow", false);
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
