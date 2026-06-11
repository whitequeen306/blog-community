import { onMounted, onUnmounted } from 'vue'
import { gsap } from 'gsap'

/**
 * 落地页轻量入场动画（仅首屏，不隐藏底部 CTA）
 */
export function useLandingMotion(rootRef) {
  let ctx
  let mm

  onMounted(() => {
    const root = rootRef.value
    if (!root) return

    ctx = gsap.context(() => {
      mm = gsap.matchMedia()

      mm.add('(prefers-reduced-motion: reduce)', () => {
        gsap.set(['.hero-eyebrow', '.hero-title__main', '.hero-lead', '.sky-mesh'], {
          autoAlpha: 1,
          y: 0,
          scale: 1,
          clearProps: 'transform',
        })
      })

      mm.add('(prefers-reduced-motion: no-preference)', () => {
        const intro = gsap.timeline({ defaults: { ease: 'power3.out' } })
        intro
          .from('.sky-mesh', { scale: 1.04, autoAlpha: 0, duration: 0.9 })
          .from('.hero-eyebrow', { y: 18, autoAlpha: 0, duration: 0.5 }, '-=0.65')
          .from('.hero-title__main', { y: 26, autoAlpha: 0, duration: 0.7 }, '-=0.35')
          .from('.hero-lead', { y: 14, autoAlpha: 0, duration: 0.55 }, '-=0.4')

        gsap.to('.hero-glow', {
          y: -8,
          duration: 3.6,
          repeat: -1,
          yoyo: true,
          ease: 'sine.inOut',
        })
      })
    }, root)
  })

  onUnmounted(() => {
    mm?.revert()
    ctx?.revert()
  })
}
