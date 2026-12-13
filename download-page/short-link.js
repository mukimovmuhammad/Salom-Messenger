'use strict';

const match = /^\/r\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\/?$/i.exec(location.pathname);
const shortId = match?.[1].toLowerCase();
const open = document.getElementById('open-short');
const hint = document.getElementById('short-hint');

if (shortId) {
  if (/Android/i.test(navigator.userAgent)) {
    // Chromium открывает установленное приложение или страницу загрузки.
    const chromium = /Chrome|Chromium|SamsungBrowser|Edge|EdgA/i.test(navigator.userAgent);
    if (chromium) {
      const fallback = encodeURIComponent('https://mukimov.site/#install');
      open.href = 'intent://short/' + shortId
        + '#Intent;scheme=salom;package=com.mukimov.salom;S.browser_fallback_url=' + fallback + ';end';
    } else {
      open.href = 'salom://short/' + shortId;
    }
    open.hidden = false;
  } else {
    hint.textContent = 'Открой эту ссылку на Android с установленным Саломом.';
  }
} else {
  hint.textContent = 'Ссылка на видео неполная.';
}
