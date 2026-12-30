<script setup lang="ts">
import { useId } from 'vue'

const scope = useId()
const id = (part: string) => scope + '-' + part
const paint = (part: string) => 'url(#' + id(part) + ')'

// Static paths batch the windows into two planes. Repaint, undo and
// export always produce the same skyline, with no timer or random state.
function buildings(near: boolean) {
  const blocks: string[] = []
  const sides: string[] = []
  const roofs: string[] = []
  for (let i = 0, x = 0; x < 810; i++) {
    const width = 10 + ((i * 17 + (near ? 5 : 0)) % 19)
    const height = Math.round(
      (near ? 24 : 54) + 17 * (1 + Math.sin(7 * i)) + ((i * 37) % (near ? 36 : 60))
    )
    const top = 265 - height
    blocks.push('M' + x + ' ' + top + 'h' + width + 'v' + height + 'h-' + width + 'Z')
    sides.push('M' + x + ' ' + top + 'v' + height)
    if (i % 3) roofs.push('M' + x + ' ' + top + 'h' + width)
    x += width + (near ? 1 : 3)
  }
  return { blocks: blocks.join(''), sides: sides.join(''), roofs: roofs.join('') }
}
const front = buildings(true)
const back = buildings(false)
</script>

<template>
  <svg viewBox="0 0 810 335" preserveAspectRatio="none" aria-hidden="true" focusable="false">
    <defs>
      <linearGradient :id="id('sky')" x2="0" y2="1">
        <stop stop-color="#07172f" />
        <stop offset=".36" stop-color="#103a67" />
        <stop offset=".72" stop-color="#08629a" />
        <stop offset="1" stop-color="#553f72" />
      </linearGradient>
      <radialGradient :id="id('halo')">
        <stop stop-color="currentColor" stop-opacity=".72" />
        <stop offset=".53" stop-color="#0ec9ec" stop-opacity=".23" />
        <stop offset="1" stop-color="#2c8dfa" stop-opacity="0" />
      </radialGradient>
      <radialGradient :id="id('blink')">
        <stop stop-color="#fbffff" />
        <stop offset=".09" stop-color="#90f6ff" />
        <stop offset=".32" stop-color="#19dcff" stop-opacity=".63" />
        <stop offset="1" stop-color="#109bd6" stop-opacity="0" />
      </radialGradient>
      <linearGradient :id="id('glass')" x2=".6" y2=".94">
        <stop stop-color="#66ebfa" />
        <stop offset=".23" stop-color="#2a88cc" />
        <stop offset=".6" stop-color="#174c88" />
        <stop offset="1" stop-color="#092541" />
      </linearGradient>
      <linearGradient :id="id('bay')" x2=".1" y2="1">
        <stop stop-color="#14577e" />
        <stop offset=".52" stop-color="#0b375b" />
        <stop offset="1" stop-color="#08192f" />
      </linearGradient>
      <linearGradient :id="id('line')">
        <stop stop-color="#2f9edb" stop-opacity=".02" />
        <stop offset=".38" stop-color="#4ecbff" />
        <stop offset=".62" stop-color="currentColor" />
        <stop offset="1" stop-color="#52baef" stop-opacity=".2" />
      </linearGradient>
      <pattern :id="id('windows')" patternUnits="userSpaceOnUse" width="15" height="19">
        <path
          stroke-width="1.5"
          stroke="#83e9fa"
          d="M0 3h3m4 0h4M2 8h4m3 0h1M0 15h5m4 0h4"
          opacity=".63"
        />
        <path stroke="#ffc078" stroke-width="1.4" d="M1 5h2m6 7h3m-8 6h2" />
      </pattern>
      <pattern :id="id('wall')" patternUnits="userSpaceOnUse" width="6" height="5">
        <path d="M0 0v5M0 0h6" stroke="#97effb" stroke-width=".5" opacity=".72" />
      </pattern>
      <pattern :id="id('tide')" patternUnits="userSpaceOnUse" width="123" height="27">
        <path
          d="M0 1h45m20 0h31M18 7h23m29 1h12m9 0h10M2 14h14m5 0h7m17 1h22m13 2h30M28 23h29m16 0h8"
          stroke="#7defff"
          stroke-width=".7"
          fill="none"
        />
      </pattern>
      <pattern :id="id('stars')" width="158" height="104" patternUnits="userSpaceOnUse">
        <g fill="#b6efff">
          <circle cx="23" cy="51" r=".75" />
          <circle cx="75" cy="34" r=".9" />
          <circle cx="110" cy="98" r="1" />
          <circle cx="144" cy="57" r=".65" />
          <circle cx="60" cy="80" r=".68" />
          <circle cx="12" cy="3" r=".7" />
        </g>
      </pattern>
    </defs>
    <rect width="810" height="335" :fill="paint('sky')" />
    <ellipse cx="509" cy="204" rx="385" ry="184" :fill="paint('halo')" />
    <rect width="810" height="245" :fill="paint('stars')" opacity=".8" />
    <g fill="none" stroke="#79d7ff">
      <circle cx="483" cy="244" r="195" stroke-opacity=".24" />
      <circle
        cx="483"
        cy="244"
        r="188"
        stroke-dasharray="1 5"
        stroke-width="3"
        stroke-opacity=".4"
      />
      <circle cx="483" cy="244" r="166" stroke-dasharray="28 10 4 4 2 5" stroke-opacity=".17" />
      <path d="M98 252Q457 -43 756 163M226 242Q421 44 824 196" opacity=".47" />
      <path
        d="M322 204Q525 32 808 127"
        stroke="#69eadf"
        stroke-dasharray="3 5"
        stroke-opacity=".48"
      />
    </g>
    <circle cx="365" cy="89" r="16" :fill="paint('blink')" />
    <circle cx="637" cy="124" r="13" :fill="paint('blink')" />
    <circle cx="553" cy="65" r="2" fill="#abebff" />
    <circle cx="553" cy="65" r="5.5" stroke="#91fdff" fill="none" opacity=".55" />
    <path
      fill="#0d416d"
      opacity=".66"
      d="M0 201L145 170 190 188 225 179 245 182 340 151 405 189 524 171 578 197 622 184 650 195 790 145 810 153V293H0Z"
    />
    <g opacity=".72">
      <path :d="back.blocks" fill="#164C80" />
      <path :d="back.blocks" :fill="paint('windows')" opacity=".72" />
      <path :d="back.sides" :stroke="paint('glass')" stroke-width="3" />
      <path :d="back.roofs" stroke="currentColor" stroke-width="1.5" />
    </g>
    <g stroke-linejoin="round">
      <path d="M417 267L429 95 451 80 476 267Z" :fill="paint('glass')" />
      <path d="M451 80L437 186 433 267H417L429 95Z" fill="#0c3564" />
      <path d="M451 80L437 186 433 267H417L429 95Z" :fill="paint('windows')" />
      <path d="M417 267L429 95 451 80 476 267Z" :fill="paint('wall')" stroke="#68cbff" />
      <path
        d="M429 95L451 80 460 149M437 184L451 80"
        stroke="#b7f8ff"
        fill="none"
        stroke-width="1.8"
      />
      <path d="M482 266Q503 193 494 123L507 78 524 66Q516 165 541 266Z" :fill="paint('glass')" />
      <path d="M524 66Q496 118 509 189L517 266H541Q516 165 524 66Z" fill="#102e56" />
      <path
        d="M482 266Q503 193 494 123L507 78 524 66Q516 165 541 266Z"
        :fill="paint('wall')"
        stroke="#86edff"
        stroke-width="1.4"
      />
      <path
        d="M493 128L507 78 524 66Q496 118 509 189"
        fill="none"
        stroke="currentColor"
        stroke-width="2"
      />
      <path d="M510 75L511 50" stroke="#a3fdff" />
      <circle cx="511" cy="50" r="11" :fill="paint('blink')" />
      <path d="M551 260L552 130 568 115 581 122 584 260Z" fill="#0a3869" stroke="#2b9fc4" />
      <path d="M552 130L568 115V260H551Z" :fill="paint('glass')" />
      <path d="M552 130L568 115 581 122V260H552Z" :fill="paint('windows')" />
      <path d="M552 130L568 115 581 122M568 116V202" fill="none" stroke="#c6faff" />
      <path
        d="M348 253L365 147 369 100 372 147 390 253Z"
        fill="#155887"
        stroke="#37cdec"
        stroke-width="1.3"
      />
      <path d="M359 176L380 176 391 240H348Z" :fill="paint('windows')" />
      <path d="M369 146V89" stroke="#abffff" />
      <ellipse cx="369" cy="153" rx="13" ry="6" fill="#1761a7" stroke="#62e9ff" stroke-width="2" />
      <ellipse cx="369" cy="130" rx="7" ry="4" fill="#9aefff" />
      <circle cx="369" cy="90" r="10" :fill="paint('blink')" />
    </g>
    <g opacity="1">
      <path :d="front.blocks" fill="#08284D" />
      <path :d="front.blocks" :fill="paint('windows')" opacity=".72" />
      <path :d="front.sides" :stroke="paint('glass')" stroke-width="3" />
      <path :d="front.roofs" stroke="currentColor" stroke-width="1.5" />
    </g>
    <path d="M0 263H810V335H0Z" :fill="paint('bay')" />
    <path
      v-for="n in 15"
      :key="n"
      :transform="'translate(0,' + n * 3 + ')'"
      d="M185 266h580"
      :stroke="n % 3 === 0 ? '#ffd895' : 'currentColor'"
      stroke-width="1.3"
      stroke-dasharray="7 82 12 61 8 35"
      :stroke-dashoffset="(n * 53) % 127"
      :opacity="(16 - n) * 0.045"
    />
    <rect width="810" height="70" y="265" :fill="paint('tide')" opacity=".37" />
    <g fill="none">
      <path d="M170 258Q430 269 834 245" stroke="#082344" stroke-width="7" />
      <path d="M170 258Q430 269 834 245" stroke="#ffe4a6" stroke-width="2" stroke-dasharray="2 3" />
      <path
        d="M568 262Q651 228 664 164Q686 247 786 248M626 257L664 164 701 255"
        stroke="#a2ffff"
        stroke-width="1.4"
      />
      <path d="M650 257L664 162 672 257" stroke="#0eaee6" stroke-width="6" />
      <path d="M650 257L664 162 672 257" stroke="#d9ffff" stroke-width="1.8" />
      <path d="M607 258L664 165 731 252M590 259L664 165 748 250" stroke="#98cde2" opacity=".76" />
      <path d="M2 325C307 351 507 241 815 278" :stroke="paint('line')" stroke-width="2.5" />
      <path d="M28 331C323 351 541 232 850 294" :stroke="paint('line')" opacity=".75" />
      <path d="M176 316C363 338 618 208 821 276" stroke="#2c98e1" opacity=".64" />
      <path
        d="M270 324C546 260 693 273 810 298"
        stroke="#fcbd74"
        stroke-width="1.5"
        opacity=".78"
      />
    </g>
    <ellipse
      cx="476"
      cy="284"
      rx="65"
      ry="9"
      :fill="paint('blink')"
      transform="rotate(-7 476 284)"
    />
  </svg>
</template>
