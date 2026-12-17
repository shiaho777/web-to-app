import { onMounted, onUnmounted, watch } from 'vue'
import { useRoute } from 'vitepress'

export function returnToStart(container: Window | Element) {
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const nearby = 'scrollY' in container
    ? container.scrollY <= container.innerHeight
    : container.scrollTop <= container.clientHeight
  container.scrollTo({ top: 0, behavior: nearby && !reduce ? 'smooth' : 'instant' })
}

function revealMenuItem() {
  const panel = document.querySelector<HTMLElement>('.VPSidebar')
  const current = panel?.querySelector<HTMLElement>('.is-active > .item')
  if (!panel || !current || !current.offsetHeight) return
  const { top, bottom } = panel.getBoundingClientRect()
  const item = current.getBoundingClientRect()
  const inset = (panel.querySelector('.curtain')?.clientHeight ?? 0) +
    (panel.querySelector('.section-filter')?.clientHeight ?? 0)
  if (item.top < top + inset || item.bottom > bottom - 12) {
    const group = current.closest('.group')?.getBoundingClientRect().top ?? item.top
    const first = item.bottom - group <= bottom - top - inset - 12 ? group : item.top - 60
    panel.scrollTop += first - top - inset
  }
}

export function useMotion() {
  const route = useRoute()
  let frame: number
  let transition: Animation | undefined
  let reduce: MediaQueryList

  function cancelTransition() {
    transition?.cancel()
    transition = undefined
  }

  function dismissMenu(event: KeyboardEvent) {
    if (event.key !== 'Escape' || event.defaultPrevented || document.querySelector('.VPLocalSearchBox')) return
    const menu = document.querySelector<HTMLButtonElement>('.VPNavBarHamburger.active')
    if (menu) {
      menu.click()
      menu.focus({ preventScroll: true })
    }
  }

  function afterNavigation() {
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(revealMenuItem)
    const previous = (transition?.effect as KeyframeEffect | undefined)?.target
    const style = previous instanceof HTMLElement ? getComputedStyle(previous) : undefined
    const start = style?.translate && style.translate !== 'none' ? style.translate : '0 7px'
    const translate = location.hash ? '0 0' : start
    const opacity = style ? Number(style.opacity) : .72
    cancelTransition()
    if (reduce.matches) return
    const content = document.querySelector<HTMLElement>('.VPDoc .content-container, .VPHome, .NotFound')
    if (!content?.animate) return
    const spring = getComputedStyle(content).getPropertyValue('--wta-spring').trim()
    transition = content.animate([
      { opacity, translate },
      { opacity: 1, translate: '0 0' }
    ], { duration: 260, easing: spring || 'ease-out' })
    const active = transition
    active.onfinish = () => {
      if (active === transition) transition = undefined
    }
  }

  onMounted(() => {
    reduce = window.matchMedia('(prefers-reduced-motion: reduce)')
    reduce.addEventListener?.('change', cancelTransition)
    frame = requestAnimationFrame(revealMenuItem)
    watch(() => route.path, afterNavigation, { flush: 'post' })
    window.addEventListener('keydown', dismissMenu)
  })

  onUnmounted(() => {
    reduce.removeEventListener?.('change', cancelTransition)
    window.removeEventListener('keydown', dismissMenu)
    cancelAnimationFrame(frame)
    cancelTransition()
  })
}
