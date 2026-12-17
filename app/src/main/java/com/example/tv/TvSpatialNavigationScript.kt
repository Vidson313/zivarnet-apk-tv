package com.example.tv

object TvSpatialNavigationScript {

    val injectionScript: String = """
        (function() {
            if (window.__zivarnetTv && window.__zivarnetTv.initialized) {
                window.__zivarnetTv.refreshFocusables();
                return;
            }

            const STYLE_ID = '__zivarnet_tv_style';
            if (!document.getElementById(STYLE_ID)) {
                const style = document.createElement('style');
                style.id = STYLE_ID;
                style.textContent = `
                    * {
                        -webkit-tap-highlight-color: transparent !important;
                    }
                    [data-ztv-focused="true"] {
                        outline: 3px solid #38BDF8 !important;
                        outline-offset: 3px !important;
                        box-shadow: 0 0 0 6px rgba(56, 189, 248, 0.28), 0 10px 26px rgba(0, 0, 0, 0.55) !important;
                        border-radius: 8px !important;
                        position: relative;
                        z-index: 2147483000;
                        transition: outline-color 0.12s ease, box-shadow 0.12s ease, transform 0.12s ease;
                    }
                    input[data-ztv-focused="true"],
                    textarea[data-ztv-focused="true"],
                    select[data-ztv-focused="true"] {
                        outline: 3px solid #E5A93C !important;
                        box-shadow: 0 0 0 6px rgba(229, 169, 60, 0.30) !important;
                    }
                    ::-webkit-scrollbar {
                        width: 6px;
                        height: 6px;
                    }
                    ::-webkit-scrollbar-track {
                        background: #090C12;
                    }
                    ::-webkit-scrollbar-thumb {
                        background: #2B364A;
                        border-radius: 3px;
                    }
                `;
                (document.head || document.documentElement).appendChild(style);
            }

            let currentFocused = null;

            function isElementVisible(el) {
                if (!el || !el.getBoundingClientRect) return false;
                const style = window.getComputedStyle(el);
                if (style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity) === 0) {
                    return false;
                }
                if (el.disabled || el.getAttribute('aria-hidden') === 'true') {
                    return false;
                }
                const rect = el.getBoundingClientRect();
                if (rect.width < 10 || rect.height < 10) return false;
                // Exclude giant outer layout wrappers
                if (rect.width > window.innerWidth * 0.92 && rect.height > window.innerHeight * 0.85) {
                    return false;
                }
                return true;
            }

            function isTextInput(el) {
                if (!el) return false;
                const tag = el.tagName;
                if (tag === 'TEXTAREA') return true;
                if (tag === 'INPUT') {
                    const type = (el.getAttribute('type') || 'text').toLowerCase();
                    return ['text', 'search', 'password', 'email', 'url', 'tel', 'number'].includes(type);
                }
                return el.isContentEditable === true;
            }

            function notifyInputState(el) {
                try {
                    if (window.ZivarnetBridge && window.ZivarnetBridge.onInputFocusChanged) {
                        window.ZivarnetBridge.onInputFocusChanged(isTextInput(el));
                    }
                } catch (e) {}
            }

            function bindVideoListeners(video) {
                if (!video || video.__ztvBound) return;
                video.__ztvBound = true;
                const report = () => {
                    try {
                        const playing = !!(video && !video.paused && !video.ended && video.readyState > 2);
                        if (window.ZivarnetBridge && window.ZivarnetBridge.onVideoStateChanged) {
                            window.ZivarnetBridge.onVideoStateChanged(playing);
                        }
                    } catch (e) {}
                };
                video.addEventListener('play', report);
                video.addEventListener('playing', report);
                video.addEventListener('pause', report);
                video.addEventListener('ended', report);
            }

            function refreshFocusables() {
                const selectors = [
                    'a[href]',
                    'button',
                    'input:not([type="hidden"])',
                    'select',
                    'textarea',
                    'summary',
                    'video',
                    '[role="button"]',
                    '[role="link"]',
                    '[role="tab"]',
                    '[role="menuitem"]',
                    '[role="switch"]',
                    '[role="checkbox"]',
                    '[onclick]',
                    '[tabindex]:not([tabindex="-1"])',
                    '.btn',
                    '.button',
                    '.swiper-slide',
                    '.owl-item'
                ].join(',');

                document.querySelectorAll(selectors).forEach(el => {
                    if (!el.hasAttribute('tabindex') && isElementVisible(el)) {
                        el.setAttribute('tabindex', '0');
                    }
                });
                document.querySelectorAll('video').forEach(bindVideoListeners);
            }

            function getCandidates() {
                refreshFocusables();
                const candidates = [];
                const seen = new Set();
                const all = document.querySelectorAll('[tabindex]:not([tabindex="-1"]), a[href], button, input:not([type="hidden"]), select, textarea, summary, video, [role="button"], [role="link"], [role="tab"], [onclick]');

                all.forEach(el => {
                    if (seen.has(el) || !isElementVisible(el)) return;
                    seen.add(el);
                    candidates.push(el);
                });

                // Also detect clickable pointer elements (common in JS streaming themes)
                document.querySelectorAll('div, li, span, article, figure, img, i, svg').forEach(el => {
                    if (seen.has(el) || !isElementVisible(el)) return;
                    const st = window.getComputedStyle(el);
                    if (st.cursor === 'pointer') {
                        // Avoid duplicating if parent anchor/button is already in seen
                        let parent = el.parentElement;
                        let coveredByParent = false;
                        while (parent && parent !== document.body) {
                            if (seen.has(parent)) {
                                coveredByParent = true;
                                break;
                            }
                            parent = parent.parentElement;
                        }
                        if (!coveredByParent) {
                            seen.add(el);
                            if (!el.hasAttribute('tabindex')) el.setAttribute('tabindex', '0');
                            candidates.push(el);
                        }
                    }
                });

                return candidates;
            }

            function setFocus(el, shouldScroll) {
                if (!el) return;
                if (currentFocused && currentFocused !== el) {
                    currentFocused.removeAttribute('data-ztv-focused');
                }
                currentFocused = el;
                el.setAttribute('data-ztv-focused', 'true');
                try {
                    el.focus({ preventScroll: true });
                } catch (e) {
                    try { el.focus(); } catch (_) {}
                }
                notifyInputState(el);
                if (shouldScroll !== false) {
                    try {
                        el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'center' });
                    } catch (e) {
                        el.scrollIntoView();
                    }
                }
            }

            function pickInitialFocus() {
                const candidates = getCandidates();
                if (!candidates.length) return null;
                const vw = window.innerWidth;
                const vh = window.innerHeight;
                const visible = candidates.filter(el => {
                    const r = el.getBoundingClientRect();
                    return r.bottom > 0 && r.top < vh && r.right > 0 && r.left < vw;
                });
                const pool = visible.length ? visible : candidates;
                // Pick top-most, then right-most for RTL Persian layout
                pool.sort((a, b) => {
                    const ra = a.getBoundingClientRect();
                    const rb = b.getBoundingClientRect();
                    if (Math.abs(ra.top - rb.top) > 24) return ra.top - rb.top;
                    return rb.right - ra.right;
                });
                return pool[0];
            }

            function move(direction) {
                const candidates = getCandidates();
                if (!candidates.length) {
                    scrollPageFallback(direction);
                    return 'SCROLLED';
                }

                if (!currentFocused || !document.contains(currentFocused) || !isElementVisible(currentFocused)) {
                    const initial = pickInitialFocus();
                    if (initial) {
                        setFocus(initial, true);
                        return 'MOVED';
                    }
                }

                const curRect = currentFocused.getBoundingClientRect();
                const cx = curRect.left + curRect.width / 2;
                const cy = curRect.top + curRect.height / 2;

                let best = null;
                let bestScore = Infinity;

                for (const el of candidates) {
                    if (el === currentFocused) continue;
                    // Skip nested child/ancestor of currentFocused unless it's distinct interactive control
                    if (currentFocused.contains(el) || el.contains(currentFocused)) {
                        const r = el.getBoundingClientRect();
                        if (Math.abs(r.width - curRect.width) < 16 && Math.abs(r.height - curRect.height) < 16) {
                            continue;
                        }
                    }
                    const r = el.getBoundingClientRect();
                    const ex = r.left + r.width / 2;
                    const ey = r.top + r.height / 2;
                    const dx = ex - cx;
                    const dy = ey - cy;

                    let primary = 0;
                    let secondary = 0;
                    let overlaps = false;

                    if (direction === 'up') {
                        if (dy >= -4) continue;
                        primary = -dy;
                        secondary = Math.abs(dx);
                        overlaps = Math.max(curRect.left, r.left) < Math.min(curRect.right, r.right);
                    } else if (direction === 'down') {
                        if (dy <= 4) continue;
                        primary = dy;
                        secondary = Math.abs(dx);
                        overlaps = Math.max(curRect.left, r.left) < Math.min(curRect.right, r.right);
                    } else if (direction === 'left') {
                        if (dx >= -4) continue;
                        primary = -dx;
                        secondary = Math.abs(dy);
                        overlaps = Math.max(curRect.top, r.top) < Math.min(curRect.bottom, r.bottom);
                    } else if (direction === 'right') {
                        if (dx <= 4) continue;
                        primary = dx;
                        secondary = Math.abs(dy);
                        overlaps = Math.max(curRect.top, r.top) < Math.min(curRect.bottom, r.bottom);
                    }

                    // Penalize distant off-axis candidates if they don't overlap on the cross-axis
                    const crossWeight = overlaps ? 0.65 : 2.6;
                    const score = primary + secondary * crossWeight;

                    if (score < bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }

                if (best) {
                    setFocus(best, true);
                    return 'MOVED';
                }

                scrollPageFallback(direction);
                return 'SCROLLED';
            }

            function scrollPageFallback(direction) {
                const stepY = Math.round(window.innerHeight * 0.45);
                const stepX = Math.round(window.innerWidth * 0.35);
                if (direction === 'down') window.scrollBy({ top: stepY, behavior: 'smooth' });
                else if (direction === 'up') window.scrollBy({ top: -stepY, behavior: 'smooth' });
                else if (direction === 'left') window.scrollBy({ left: -stepX, behavior: 'smooth' });
                else if (direction === 'right') window.scrollBy({ left: stepX, behavior: 'smooth' });
            }

            function activate() {
                const target = (currentFocused && document.contains(currentFocused))
                    ? currentFocused
                    : document.activeElement;
                if (!target || target === document.body) return false;

                try { target.focus(); } catch (e) {}
                notifyInputState(target);

                if (isTextInput(target)) {
                    target.click();
                    return true;
                }

                const rect = target.getBoundingClientRect();
                const clientX = rect.left + rect.width / 2;
                const clientY = rect.top + rect.height / 2;

                ['pointerdown', 'mousedown', 'pointerup', 'mouseup'].forEach(evtType => {
                    try {
                        target.dispatchEvent(new MouseEvent(evtType, {
                            bubbles: true,
                            cancelable: true,
                            view: window,
                            clientX: clientX,
                            clientY: clientY
                        }));
                    } catch (e) {}
                });
                target.click();
                return true;
            }

            function blurInput() {
                if (document.activeElement && isTextInput(document.activeElement)) {
                    document.activeElement.blur();
                    notifyInputState(null);
                    return true;
                }
                return false;
            }

            function findActiveVideo() {
                const videos = Array.from(document.querySelectorAll('video'));
                if (!videos.length) return null;
                const playing = videos.find(v => !v.paused && !v.ended);
                if (playing) return playing;
                videos.sort((a, b) => {
                    const ra = a.getBoundingClientRect();
                    const rb = b.getBoundingClientRect();
                    return (rb.width * rb.height) - (ra.width * ra.height);
                });
                return videos[0];
            }

            function mediaAction(action) {
                const video = findActiveVideo();
                if (!video) return false;
                bindVideoListeners(video);
                switch (action) {
                    case 'play_pause':
                        if (video.paused) video.play().catch(() => {});
                        else video.pause();
                        return true;
                    case 'play':
                        video.play().catch(() => {});
                        return true;
                    case 'pause':
                        video.pause();
                        return true;
                    case 'forward':
                        video.currentTime = Math.min((video.duration || Infinity), video.currentTime + 10);
                        return true;
                    case 'rewind':
                        video.currentTime = Math.max(0, video.currentTime - 10);
                        return true;
                    case 'stop':
                        video.pause();
                        video.currentTime = 0;
                        return true;
                }
                return false;
            }

            function scrollForCursor(xNorm, yNorm) {
                const margin = 0.08;
                const speed = 36;
                let dx = 0;
                let dy = 0;
                if (yNorm < margin) dy = -speed;
                else if (yNorm > 1 - margin) dy = speed;
                if (xNorm < margin) dx = -speed;
                else if (xNorm > 1 - margin) dx = speed;
                if (dx !== 0 || dy !== 0) {
                    window.scrollBy(dx, dy);
                }
            }

            document.addEventListener('focusin', (e) => {
                notifyInputState(e.target);
            }, true);
            document.addEventListener('focusout', () => {
                setTimeout(() => notifyInputState(document.activeElement), 50);
            }, true);

            const observer = new MutationObserver(() => {
                refreshFocusables();
            });
            observer.observe(document.documentElement, { childList: true, subtree: true });

            refreshFocusables();
            setTimeout(() => {
                if (!currentFocused) {
                    const initial = pickInitialFocus();
                    if (initial) setFocus(initial, false);
                }
            }, 350);

            window.__zivarnetTv = {
                initialized: true,
                refreshFocusables,
                move,
                activate,
                blurInput,
                mediaAction,
                scrollForCursor
            };
        })();
    """.trimIndent()
}
