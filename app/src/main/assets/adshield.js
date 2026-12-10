// CarTube ad-shield v2: aggressive YouTube ad suppression.
// Strategy:
//   1. Hide every ad container in the page (CSS).
//   2. When an ad pod starts, immediately end it: click skip, seek to the end,
//      speed through remaining ad time, mute. YouTube then plays the real video.
//   3. Restore normal playback (unmute, 1x speed) when the real video returns.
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

    // ---------- helpers ----------
    function player() { return document.querySelector('.html5-video-player'); }
    function video() { return document.querySelector('video'); }
    function inAd() {
        var p = player();
        return !!(p && (p.classList.contains('ad-showing') ||
                        p.classList.contains('ad-interrupting')));
    }

    function skipButtonSelectors() {
        return [
            '.ytp-ad-skip-button-modern',
            '.ytp-ad-skip-button',
            '.ytp-skip-ad-button',
            '.ytp-ad-skip-button-container button',
            'button[class*="ytp-ad-skip"]',
            '.videoAdUiSkipButton'
        ];
    }

    // ---------- 2. Kill the current ad ----------
    function killCurrentAd() {
        var p = player();
        var v = video();
        if (!p || !v) return;

        // a) Click every flavour of skip button.
        var selectors = [
            '.ytp-ad-skip-button-modern',
            '.ytp-ad-skip-button',
            '.ytp-skip-ad-button',
            '.ytp-ad-skip-button-container button',
            'button[class*="ytp-ad-skip"]',
            '.videoAdUiSkipButton'
        ];
        for (var i = 0; i < selectors.length; i++) {
            var btn = document.querySelector(selectors[i]);
            if (btn) { try { btn.click(); } catch (e) {} }
        }

        // b) Jump the ad media to its very end — YouTube advances the pod.
        try {
            if (isFinite(v.duration) && v.duration > 0) {
                v.currentTime = v.duration - 0.05;
                v.playbackRate = 16; // burn through any remaining ad time
                if (v.paused) { v.play().catch(function () {}); }
            }
        } catch (e) {}

        // c) Mute while the ad is being disposed of.
        if (!v.muted) {
            v.muted = true;
            v.dataset.cartubeAdMute = '1';
        }

        // d) Dismiss persistent ad overlays.
        var closers = document.querySelectorAll('.ytp-ad-overlay-close-button');
        for (var j = 0; j < closers.length; j++) {
            try { closers[j].click(); } catch (e) {}
        }
    }

    // ---------- 3. Restore normal playback when the real video returns ----------
    function restorePlayback() {
        var v = video();
        if (!v) return;
        if (v.dataset.cartubeAdMute === '1') {
            v.muted = false;
            v.dataset.cartubeAdMute = '0';
        }
        if (v.playbackRate > 1) {
            try { v.playbackRate = 1; } catch (e) {}
        }
    }

    // ---------- 4. Main loop (10x per second) ----------
    setInterval(function () {
        try {
            if (inAd()) {
                killCurrentAd();
            } else {
                restorePlayback();
            }
        } catch (e) { /* keep polling */ }
    }, 100);

    // ---------- 5. Catch dynamically inserted ad elements ----------
    var observer = new MutationObserver(function () {
        try {
            if (inAd()) { killCurrentAd(); }
        } catch (e) { /* ignore */ }
    });
    observer.observe(document.documentElement, { childList: true, subtree: true });

    console.log('[CarTube] ad shield v2 active');
})();
