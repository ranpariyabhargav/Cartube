// CarTube ad-shield: injected into every page load.
// Hides ad containers and auto-skips YouTube video ads (Brave-style).
(function () {
    'use strict';

    // ---------- CSS: hide ad containers ----------
    const css = `
        ytd-display-ad-renderer,
        ytd-promoted-video-renderer,
        ytd-compact-promoted-video-renderer,
        ytd-promoted-sparkles-web-renderer,
        ytd-promoted-sparkles-text-search-renderer,
        ytd-in-feed-ad-layout-renderer,
        ytd-banner-promo-renderer,
        ytd-statement-banner-renderer,
        ytd-video-masthead-ad-v3-renderer,
        ytm-promoted-video-renderer,
        .ytd-display-ad-renderer,
        .ad-container,
        .video-ads,
        .ytp-ad-module,
        #masthead-ad,
        #player-ads,
        #offer-module,
        #related #masthead-ad,
        ytd-ad-slot-renderer,
        ytd-companion-slot-renderer,
        ytp-ad-overlay-container,
        .ytp-ad-text-overlay,
        .ytp-ad-image-overlay {
            display: none !important;
            visibility: hidden !important;
        }
    `;
    const style = document.createElement('style');
    style.textContent = css;
    (document.head || document.documentElement).appendChild(style);

    // ---------- Video ad auto-skip ----------
    let skipTimer = null;

    function clickSkipButton() {
        // The "Skip ad" button in the player.
        const selectors = [
            '.ytp-ad-skip-button',
            '.ytp-ad-skip-button-modern',
            '.ytp-ad-skip-button',
            '.ytp-skip-ad-button',
            'button[class*="ytp-ad-skip"]',
        ];
        for (const sel of selectors) {
            const btn = document.querySelector(sel);
            if (btn && btn.offsetParent !== null) {
                btn.click();
                return true;
            }
        }
        return false;
    }

    function fastForwardVideoAd() {
        const player = document.querySelector('.html5-video-player');
        const video = document.querySelector('video');
        if (!player || !video) return;

        const adShowing = player.classList.contains('ad-showing');
        if (!adShowing) return;

        // Try the skip button first.
        clickSkipButton();

        // If still forced to watch, jump to the end of the ad.
        if (video && video.duration && isFinite(video.duration)) {
            try { video.currentTime = video.duration - 0.1; } catch (e) { /* ignore */ }
        }
        // Mute the ad so no audio leaks through.
        if (video.muted === false && video.dataset.cartubeAdMute !== '1') {
            video.muted = true;
            video.dataset.cartubeAdMute = '1';
        }
    }

    function unmuteAfterAd() {
        const player = document.querySelector('.html5-video-player');
        const video = document.querySelector('video');
        if (!video) return;
        const adShowing = player && player.classList.contains('ad-showing');
        if (!adShowing && video.dataset.cartubeAdMute === '1') {
            video.muted = false;
            video.dataset.cartubeAdMute = '0';
        }
    }

    function tick() {
        try {
            fastForwardVideoAd();
            clickSkipButton();
            unmuteAfterAd();
        } catch (e) { /* keep polling */ }
    }

    // Poll frequently while an ad is likely playing.
    skipTimer = setInterval(tick, 300);

    // ---------- Mutation observer: catch dynamically inserted ads ----------
    const observer = new MutationObserver(function () {
        try { clickSkipButton(); } catch (e) { /* ignore */ }
    });
    observer.observe(document.documentElement, { childList: true, subtree: true });

    console.log('[CarTube] ad shield active');
})();
