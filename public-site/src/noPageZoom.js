// The website and the web management console do not zoom, as the apps do not (maintainer
// 2026-12-16: “管理端网页端也不允许缩放”, “禁止网页两指缩放”). Chrome on Android follows the viewport's
// user-scalable=no and the root's touch-action: pan-x pan-y (styles.css, manage.css); Safari on
// iPhone ignores user-scalable=no, so its pinch is stopped here: the gesture events it sends for
// two fingers, and a move of two or more fingers. One finger scrolls and pulls to refresh as before.

export function preventPageZoom() {
  const stop = (event) => {
    if (event.cancelable) event.preventDefault()
  }
  for (const type of ['gesturestart', 'gesturechange', 'gestureend']) {
    document.addEventListener(type, stop, { passive: false })
  }
  document.addEventListener(
    'touchmove',
    (event) => {
      if (event.touches.length > 1) stop(event)
    },
    { passive: false }
  )
}
