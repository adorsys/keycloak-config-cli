// Extra JavaScript for keycloak-config-cli documentation

let lastTrackedArticlePath = null;

function emitAnalytics(eventName, parameters) {
  if (typeof window.gtag !== 'function') {
    return;
  }
  window.gtag('event', eventName, parameters);
}

function isArticlePath(pathname) {
  return pathname.startsWith('/keycloak-config-cli/blog/') &&
    !pathname.match(/\/blog\/(archive|category|tag)\//) &&
    pathname !== '/keycloak-config-cli/blog/';
}

function classifyArticleDestination(url) {
  if (url.pathname === '/keycloak-config-cli/quick-start/' ||
      url.pathname.startsWith('/keycloak-config-cli/quick-start/')) {
    return 'quick_start';
  }
  if (url.hostname === 'github.com') {
    return 'github';
  }
  if (url.origin === window.location.origin &&
      url.pathname.startsWith('/keycloak-config-cli/') &&
      !url.pathname.startsWith('/keycloak-config-cli/blog/')) {
    return 'documentation';
  }
  return 'external';
}

// Bind explicit and inferred article actions, including after instant navigation.
function bindArticleAnalytics() {
  if (isArticlePath(window.location.pathname) &&
      lastTrackedArticlePath !== window.location.pathname) {
    lastTrackedArticlePath = window.location.pathname;
    emitAnalytics('article_view', {
      page_path: window.location.pathname,
      page_title: document.title
    });
  }

  document.querySelectorAll('[data-analytics-event]').forEach(link => {
    if (link.dataset.analyticsBound === 'true') {
      return;
    }
    link.dataset.analyticsBound = 'true';

    link.addEventListener('click', function() {
      emitAnalytics(this.dataset.analyticsEvent, {
        event_label: this.dataset.analyticsLabel || this.textContent.trim(),
        link_url: this.href,
        page_path: window.location.pathname
      });
    });
  });

  if (isArticlePath(window.location.pathname)) {
    document.querySelectorAll('.md-content a[href]').forEach(link => {
      if (link.dataset.navigationAnalyticsBound === 'true') {
        return;
      }
      link.dataset.navigationAnalyticsBound = 'true';
      link.addEventListener('click', function() {
        const url = new URL(this.href, window.location.href);
        const destinationType = classifyArticleDestination(url);
        emitAnalytics('blog_navigation', {
          destination_type: destinationType,
          link_url: url.href,
          link_text: this.textContent.trim(),
          page_path: window.location.pathname
        });
        if (destinationType === 'quick_start') {
          emitAnalytics('quick_start_conversion', {
            source_path: window.location.pathname,
            link_url: url.href
          });
        }
      });
    });
  }

  document.querySelectorAll('video[data-analytics-label]').forEach(video => {
    if (video.dataset.analyticsBound === 'true') {
      return;
    }
    video.dataset.analyticsBound = 'true';
    const milestones = new Set();
    const base = () => ({
      video_label: video.dataset.analyticsLabel,
      page_path: window.location.pathname
    });
    video.addEventListener('play', () => {
      if (!milestones.has('start')) {
        milestones.add('start');
        emitAnalytics('video_start', base());
      }
    });
    video.addEventListener('timeupdate', () => {
      if (!video.duration) return;
      [25, 50, 75].forEach(percent => {
        if (video.currentTime / video.duration * 100 >= percent &&
            !milestones.has(percent)) {
          milestones.add(percent);
          emitAnalytics('video_progress', {
            ...base(),
            video_percent: percent
          });
        }
      });
    });
    video.addEventListener('ended', () => {
      emitAnalytics('video_complete', base());
    });
  });
}

if (typeof document$ !== 'undefined') {
  document$.subscribe(bindArticleAnalytics);
} else {
  document.addEventListener('DOMContentLoaded', bindArticleAnalytics);
}

// Add copy to clipboard functionality for code blocks
document.addEventListener('DOMContentLoaded', function() {

  // Highlight active nav items
  const currentPath = window.location.pathname;
  const navLinks = document.querySelectorAll('.md-tabs__link, .md-nav__link');
  
  navLinks.forEach(link => {
    const href = link.getAttribute('href');
    if (href && currentPath.includes(href.replace('/', ''))) {
      link.classList.add('md-tabs__link--active');
    }
  });

  // Smooth scroll for anchor links
  document.querySelectorAll('a[href^="#"]').forEach(anchor => {
    anchor.addEventListener('click', function (e) {
      e.preventDefault();
      const target = document.querySelector(this.getAttribute('href'));
      if (target) {
        target.scrollIntoView({
          behavior: 'smooth',
          block: 'start'
        });
      }
    });
  });

  // Add hover effect to cards
  const cards = document.querySelectorAll('.feature-card, .guide-card, .community-card, .download-card, .blog-card');
  cards.forEach(card => {
    card.addEventListener('mouseenter', function() {
      this.style.transform = 'translateY(-4px)';
    });
    card.addEventListener('mouseleave', function() {
      this.style.transform = 'translateY(0)';
    });
  });
});

// Terminal animation for landing page
function typeTerminal(element, text, speed = 50) {
  let i = 0;
  element.textContent = '';
  
  function type() {
    if (i < text.length) {
      element.textContent += text.charAt(i);
      i++;
      setTimeout(type, speed);
    }
  }
  
  type();
}
