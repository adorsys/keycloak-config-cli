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

package de.adorsys.keycloak.config.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.ClassWriter;
import org.springframework.asm.Handle;
import org.springframework.asm.MethodVisitor;
import org.springframework.asm.Opcodes;
import org.springframework.asm.SpringAsmInfo;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

/**
 * Fails when production code calls an Admin Client method that lists clients, identity providers, organizations or
 * organization members without paging parameters. Keycloak answers such a call with its first page only, or reads
 * everything in one request (#1799, #1800, #1802).
 *
 * <p>The compiled classes are checked, so a call is matched by the type that declares it and by its signature. Our own
 * helpers and unrelated methods with the same name do not match. Types are named as text because the organization types
 * do not exist in every supported Admin Client.
 */
class UnpagedAdminClientCallsTest {

    private static final String RESOURCE_PACKAGE = "org/keycloak/admin/client/resource/";

    /** Unpaged method (declaring type, name and parameters) to the paged alternative. */
    private static final Map<String, String> UNPAGED_CALLS = Map.of(
            RESOURCE_PACKAGE + "ClientsResource.findAll()", "ClientRepository.getAll(realmName)",
            RESOURCE_PACKAGE + "ClientsResource.findAll(Z)", "ClientRepository.getAll(realmName)",
            RESOURCE_PACKAGE + "IdentityProvidersResource.findAll()", "IdentityProviderRepository.getAll(realmName)",
            RESOURCE_PACKAGE + "OrganizationsResource.getAll()", "OrganizationRepository.getAll(realmName)",
            RESOURCE_PACKAGE + "OrganizationsResource.search(Ljava/lang/String;)", "OrganizationRepository.getAll(realmName)",
            RESOURCE_PACKAGE + "OrganizationsResource.searchByAttribute(Ljava/lang/String;)",
            "OrganizationRepository.getAll(realmName)",
            RESOURCE_PACKAGE + "OrganizationMembersResource.getAll()",
            "OrganizationRepository.getMembers(realmName, organizationId)"
    );

    @Test
    void productionCodeShouldNotCallUnpagedAdminClientMethods() throws IOException, URISyntaxException {
        Path classes = Path.of(ClientRepository.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Path> classFiles;
        try (Stream<Path> files = Files.walk(classes)) {
            classFiles = files.filter(file -> file.toString().endsWith(".class")).sorted().toList();
        }

        List<String> violations = new ArrayList<>();
        for (Path classFile : classFiles) {
            violations.addAll(findUnpagedCalls(Files.readAllBytes(classFile)));
        }

        assertThat("No compiled classes found in " + classes, classFiles, is(not(empty())));
        assertThat(String.join("\n", violations), violations, is(empty()));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ClientsResource             | findAll | ()Ljava/util/List;  | ClientRepository.getAll",
            "ClientsResource             | findAll | (Z)Ljava/util/List; | ClientRepository.getAll",
            "IdentityProvidersResource   | findAll | ()Ljava/util/List;  | IdentityProviderRepository.getAll",
            "OrganizationsResource       | getAll  | ()Ljava/util/List;  | OrganizationRepository.getAll",
            "OrganizationsResource       | search  | (Ljava/lang/String;)Ljava/util/List; | OrganizationRepository.getAll",
            "OrganizationsResource       | searchByAttribute | (Ljava/lang/String;)Ljava/util/List; | OrganizationRepository.getAll",
            "OrganizationMembersResource | getAll  | ()Ljava/util/List;  | OrganizationRepository.getMembers",
    })
    void shouldReportAnUnpagedCallFromANewCaller(String type, String method, String descriptor, String alternative) {
        String owner = RESOURCE_PACKAGE + type;

        assertThat(findUnpagedCalls(callerOf(owner, method, descriptor)), contains(allOf(
                containsString("example.NewImportService.doImport"),
                containsString(type + "." + method),
                containsString(alternative)
        )));
        assertThat(findUnpagedCalls(callerWithMethodReferenceTo(owner, method, descriptor)), contains(
                containsString(type + "." + method)
        ));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // paged overloads
            "org/keycloak/admin/client/resource/ClientsResource | findAll "
                    + "| (Ljava/lang/String;Ljava/lang/Boolean;Ljava/lang/Boolean;Ljava/lang/Integer;Ljava/lang/Integer;)Ljava/util/List;",
            "org/keycloak/admin/client/resource/OrganizationsResource | list "
                    + "| (Ljava/lang/Integer;Ljava/lang/Integer;)Ljava/util/List;",
            "org/keycloak/admin/client/resource/OrganizationsResource | search "
                    + "| (Ljava/lang/String;Ljava/lang/Boolean;Ljava/lang/Integer;Ljava/lang/Integer;)Ljava/util/List;",
            "org/keycloak/admin/client/resource/OrganizationsResource | searchByAttribute "
                    + "| (Ljava/lang/String;Ljava/lang/Integer;Ljava/lang/Integer;)Ljava/util/List;",
            "org/keycloak/admin/client/resource/OrganizationMembersResource | search "
                    + "| (Ljava/lang/String;Ljava/lang/Boolean;Ljava/lang/Integer;Ljava/lang/Integer;)Ljava/util/List;",
            // our own helpers
            "de/adorsys/keycloak/config/repository/ClientRepository | getAll | (Ljava/lang/String;)Ljava/util/List;",
            "de/adorsys/keycloak/config/repository/IdentityProviderRepository | getAll | (Ljava/lang/String;)Ljava/util/List;",
            // unrelated methods with the same name
            "org/keycloak/admin/client/resource/ClientScopesResource | findAll | ()Ljava/util/List;",
            "org/keycloak/admin/client/resource/RealmsResource | findAll | ()Ljava/util/List;",
    })
    void shouldAcceptOtherCalls(String owner, String method, String descriptor) {
        assertThat(findUnpagedCalls(callerOf(owner, method, descriptor)), is(empty()));
        assertThat(findUnpagedCalls(callerWithMethodReferenceTo(owner, method, descriptor)), is(empty()));
    }

    /** A renamed or removed Admin Client method would otherwise turn its rule off without anyone noticing. */
    @Test
    void everyRuleShouldMatchAMethodOfTheAdminClientInUse() {
        for (String call : UNPAGED_CALLS.keySet()) {
            String type = call.substring(0, call.lastIndexOf('.'));
            byte[] adminClientType = readAdminClientType(type);
            if (adminClientType == null) {
                assertThat("Only organization types may be missing: " + type, type, containsString("/Organization"));
                continue;
            }

            List<String> methods = new ArrayList<>();
            new ClassReader(adminClientType).accept(new ClassVisitor(SpringAsmInfo.ASM_VERSION) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    methods.add(toCall(type, name, descriptor));
                    return null;
                }
            }, ClassReader.SKIP_CODE);

            assertThat(methods, hasItem(call));
        }
    }

    private static byte[] readAdminClientType(String type) {
        try (var stream = UnpagedAdminClientCallsTest.class.getClassLoader().getResourceAsStream(type + ".class")) {
            return stream == null ? null : stream.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + type, e);
        }
    }

    private static List<String> findUnpagedCalls(byte[] classFile) {
        List<String> violations = new ArrayList<>();
        ClassReader reader = new ClassReader(classFile);
        String className = reader.getClassName().replace('/', '.');

        reader.accept(new ClassVisitor(SpringAsmInfo.ASM_VERSION) {
            @Override
            public MethodVisitor visitMethod(int access, String caller, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(SpringAsmInfo.ASM_VERSION) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                        check(owner, name, descriptor);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap, Object... arguments) {
                        for (Object argument : arguments) {
                            if (argument instanceof Handle handle) {
                                check(handle.getOwner(), handle.getName(), handle.getDesc());
                            }
                        }
                    }

                    private void check(String owner, String name, String descriptor) {
                        String call = toCall(owner, name, descriptor);
                        String alternative = UNPAGED_CALLS.get(call);
                        if (alternative != null) {
                            violations.add(String.format("%s.%s calls %s without paging, use %s instead",
                                    className, caller, call.replace('/', '.'), alternative));
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

        return violations;
    }

    private static String toCall(String owner, String name, String descriptor) {
        return owner + "." + name + descriptor.substring(0, descriptor.indexOf(')') + 1);
    }

    private static byte[] callerOf(String owner, String method, String descriptor) {
        return newCaller(code -> code.visitMethodInsn(Opcodes.INVOKEINTERFACE, owner, method, descriptor, true));
    }

    private static byte[] callerWithMethodReferenceTo(String owner, String method, String descriptor) {
        Handle bootstrap = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false);
        Handle reference = new Handle(Opcodes.H_INVOKEINTERFACE, owner, method, descriptor, true);
        return newCaller(code -> code.visitInvokeDynamicInsn("apply", "()Ljava/util/function/Function;", bootstrap, reference));
    }

    // Generated instead of compiled, because the organization types are missing in older Admin Clients
    private static byte[] newCaller(Consumer<MethodVisitor> body) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/NewImportService", null, "java/lang/Object", null);
        MethodVisitor code = writer.visitMethod(Opcodes.ACC_PUBLIC, "doImport", "()V", null, null);
        code.visitCode();
        body.accept(code);
        code.visitInsn(Opcodes.RETURN);
        code.visitMaxs(10, 10);
        code.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
