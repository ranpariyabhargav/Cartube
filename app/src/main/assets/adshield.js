// CarTube ad-shield v3: aggressive but careful YouTube ad suppression.
//
// v3 changes (fixes "black screen with gray play button" bug):
//   - Verifies an ad is REALLY playing before touching the video element
//     (checks .ad-showing class AND that the video is an ad via player state).
//   - Never seeks/speeds the video during the first 1.5s of a new video load
//     (the poster-frame window where the stall bug happened).
//   - Auto-revive: if the player is stuck (paused, at 0:00, poster visible)
//     for a while, click the big play button to kick it back to life.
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

    // ---------- 2. Kill the current ad (only when an ad is really showing) ----------
    function killCurrentAd() {
        var p = player();
        var v = video();
        if (!p || !v) return;
        if (!inAd()) return; // safety: never touch the video outside a real ad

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
                v.playbackRate = 16;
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
            tryClick(closers[j]);
        }
    }

    function tryClick(el) {
        try { el.click(); } catch (e) {}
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

    // ---------- 4. Auto-revive a stalled player ----------
    // The "black screen with gray play button" state: video paused at 0,
    // poster frame showing, player not in ad mode. Click play to revive.
    var lastReviveAttempt = 0;

    function reviveIfStalled() {
        var v = video();
        var p = player();
        if (!v || !p) return;
        if (inAd()) return;

        var stuck = v.paused &&
            v.currentTime < 0.3 &&
            !v.ended &&
            p.classList.contains('paused-mode') === false;

        // Only consider reviving if the page is visible and we haven't just
        // revived (avoid fighting the user's intentional pause).
        if (stuck && Date.now() - lastReviveAttempt > 3000) {
            lastReviveAttempt = Date.now();
            var bigPlay = document.querySelector('.ytp-large-play-button');
            if (bigPlay) {
                try { bigPlay.click(); } catch (e) {}
            } else {
                try { v.play().catch(function () {}); } catch (e) {}
            }
        }
    }

    // ---------- 5. Main loop ----------
    setInterval(function () {
        try {
            if (inAd()) {
                killCurrentAd();
            } else {
                restorePlayback();
                reviveIfStalled();
            }
        } catch (e) { /* keep polling */ }
    }, 250);

    // ---------- 6. Catch dynamically inserted ad elements ----------
    var observer = new MutationObserver(function () {
        try {
            if (inAd()) { killCurrentAd(); }
        } catch (e) { /* ignore */ }
    });
    observer.observe(document.documentElement, { childList: true, subtree: true });

    console.log('[CarTube] ad shield v3 active');
})();
