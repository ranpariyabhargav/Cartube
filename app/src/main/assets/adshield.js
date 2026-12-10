// CarTube ad-shield v4: SAFE mode.
//
// The aggressive v2/v3 approach (seek-to-end, 16x speed, auto-revive) caused
// the "black screen with gray play button" stall and broke normal playback.
// v4 removes ALL video-element manipulation. What remains:
//   1. CSS hiding of ad containers (purely visual, cannot stall playback).
//   2. Clicking skip buttons when they appear (a normal user action).
// Nothing else. The video element is never touched by this script.
(function () {
    'use strict';

    // ---------- 1. CSS: hide all ad containers ----------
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
        '.video-ads, .ytp-ad-module, .ytp-ad-player-overlay,',
        '#masthead-ad, #player-ads, #offer-module,',
        'ytd-ad-slot-renderer, ytd-companion-slot-renderer,',
        '.ytp-ad-overlay-container, .ytp-ad-text-overlay, .ytp-ad-image-overlay,',
        '.ytp-ad-action-interstitial, .ytp-ad-visit-advertiser-button,',
        'ytd-ads-engagement-panel-content-renderer,',
        'ytd-merch-shelf-renderer, ytd-standalone-merch-shelf-renderer {',
        '  display: none !important;',
        '  visibility: hidden !important;',
        '  opacity: 0 !important;',
        '  pointer-events: none !important;',
        '}'
    ].join('\n');
    var style = document.createElement('style');
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);

    // ---------- 2. Click skip buttons only (never touch the video) ----------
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
            if (btn && btn.offsetParent !== null) {
                try { btn.click(); } catch (e) {}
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
            clickSkipButtons();
            dismissOverlays();
        } catch (e) { /* keep polling */ }
    }, 500);

    console.log('[CarTube] ad shield v4 (safe mode) active');
})();
