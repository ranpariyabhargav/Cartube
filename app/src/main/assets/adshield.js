// CarTube ad-shield v5: non-destructive ad hiding + reliable skip clicking.
//
// Important: Never hide .video-ads, .ytp-ad-module, or .ytp-ad-player-overlay
// with display:none — YouTube's Skip Ad button lives inside those containers,
// and hiding them hides the skip button AND makes offsetParent null so auto-skip
// never clicks it. Keep the video element untouched to avoid playback stalls.
(function () {
    'use strict';

    if (window.__cartubeAdShieldActive) {
        return;
    }
    window.__cartubeAdShieldActive = true;

    // ---------- 1. CSS: hide static / banner / feed ad containers only ----------
    var css = [
        'ytd-display-ad-renderer,',
        'ytd-promoted-video-renderer,',
        'ytd-compact-promoted-video-renderer,',
        'ytd-promoted-sparkles-web-renderer,',
        'ytd-promoted-sparkles-text-search-renderer,',
        'ytd-in-feed-ad-layout-renderer,',
        'ytd-banner-promo-renderer,',
        'ytd-statement-banner-renderer,',
        'ytd-video-masthead-ad-v3-renderer,',
        'ytm-promoted-video-renderer,',
        'ytm-companion-slot,',
        'ytm-promoted-video-card,',
        '.ytd-display-ad-renderer,',
        '.ad-container,',
        '#masthead-ad, #player-ads, #offer-module,',
        'ytd-ad-slot-renderer, ytd-companion-slot-renderer,',
        '.ytp-ad-overlay-container, .ytp-ad-text-overlay, .ytp-ad-image-overlay,',
        '.ytp-ad-action-interstitial,',
        'ytd-ads-engagement-panel-content-renderer,',
        'ytd-merch-shelf-renderer, ytd-standalone-merch-shelf-renderer {',
        '  display: none !important;',
        '  visibility: hidden !important;',
        '  opacity: 0 !important;',
        '  pointer-events: none !important;',
        '}'
    ].join('\n');

    function ensureStyle() {
        if (document.getElementById('cartube-adshield-style')) return;
        var root = document.head || document.documentElement;
        if (!root) return;
        var style = document.createElement('style');
        style.id = 'cartube-adshield-style';
        style.textContent = css;
        root.appendChild(style);
    }
    ensureStyle();

    // ---------- 2. Click skip buttons when clickable ----------
    function clickSkipButtons() {
        var selectors = [
            '.ytp-ad-skip-button-modern',
            '.ytp-ad-skip-button',
            '.ytp-skip-ad-button',
            'button[class*="ytp-ad-skip"]',
            '.videoAdUiSkipButton'
        ];
        for (var i = 0; i < selectors.length; i++) {
            var btn = document.querySelector(selectors[i]);
            if (btn && !btn.disabled) {
                var rect = btn.getBoundingClientRect ? btn.getBoundingClientRect() : null;
                if (!rect || (rect.width > 0 && rect.height > 0)) {
                    try { btn.click(); } catch (e) {}
                }
            }
        }
    }

    // ---------- 3. Dismiss ad overlays ----------
    function dismissOverlays() {
        var closers = document.querySelectorAll('.ytp-ad-overlay-close-button');
        for (var j = 0; j < closers.length; j++) {
            try { closers[j].click(); } catch (e) {}
        }
    }

    // ---------- 4. Main loop (2x per second — gentle) ----------
    setInterval(function () {
        try {
            ensureStyle();
            clickSkipButtons();
            dismissOverlays();
        } catch (e) { /* keep polling */ }
    }, 500);

    console.log('[CarTube] ad shield v5 active');
})();
