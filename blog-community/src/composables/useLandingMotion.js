import { onMounted, onUnmounted } from 'vue'
import { gsap } from 'gsap'
import { ScrollTrigger } from 'gsap/ScrollTrigger'

gsap.registerPlugin(ScrollTrigger)

/**
 * 落地页入场动画（遵循官方 gsap-frameworks / gsap-performance 规范）
 * - gsap.context 限定作用域，onUnmounted revert
 * - 仅动画 transform / opacity（autoAlpha）
 * - matchMedia 尊重 prefers-reduced-motion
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
        gsap.set(
          ['.hero-eyebrow', '.hero-title__main', '.hero-lead', '.showcase-card', '.cta-buttons', '.sky-mesh'],
          { autoAlpha: 1, y: 0, scale: 1, clearProps: 'transform' },
        )
      })

      mm.add('(prefers-reduced-motion: no-preference)', () => {
        const intro = gsap.timeline({ defaults: { ease: 'power3.out' } })
        intro
          .from('.sky-mesh', { scale: 1.06, autoAlpha: 0, duration: 1.1 })
          .from('.hero-eyebrow', { y: 22, autoAlpha: 0, duration: 0.55 }, '-=0.75')
          .from('.hero-title__main', { y: 32, autoAlpha: 0, duration: 0.8 }, '-=0.38')
          .from('.hero-lead', { y: 18, autoAlpha: 0, duration: 0.65 }, '-=0.42')

        gsap.from('.showcase-intro', {
          scrollTrigger: {
            trigger: '.showcase-intro',
            start: 'top 86%',
            toggleActions: 'play none none none',
          },
          y: 28,
          autoAlpha: 0,
          duration: 0.7,
          ease: 'power2.out',
        })

        gsap.from('.showcase-card', {
          scrollTrigger: {
            trigger: '.showcase-grid',
            start: 'top 84%',
            toggleActions: 'play none none none',
          },
          y: 40,
          autoAlpha: 0,
          duration: 0.72,
          stagger: 0.12,
          ease: 'power2.out',
        })

        gsap.from('.cta-buttons', {
          scrollTrigger: {
            trigger: '.landing-cta',
            start: 'top 88%',
            toggleActions: 'play none none none',
          },
          y: 24,
          autoAlpha: 0,
          duration: 0.6,
          ease: 'power2.out',
        })

        gsap.to('.hero-glow', {
          y: -10,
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
