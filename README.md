<p align="center">
  <img src="icon.png" alt="Fculate icon" width="128" />
</p>

<h1 align="center"><strong>Fculate</strong></h1>

<p align="center">
  Lightweight, scientific calculator for Android.
</p>

---

## Features

- **Natural 2D Math Display:** Stacked fractions, mixed fractions, radicals, exponents, logarithms, definite integrals, derivatives, summations, and products.
- **Live Instant Results:** Outputs evaluate automatically as you type, with rational, surd, π, and symbolic integral/derivative results rendered in 2D mathematical form.
- **Pinch-to-Zoom & Multi-Format Copy:** 2-finger pinch-to-zoom on the display, plus one-tap copy in plain text, full-precision decimal, scientific (`×10ⁿ` / `E`), LaTeX, fractions, polar/rectangular, DMS, and prime factorization.
- **High-Precision Engine:** 110-digit `BigDecimal` math paired with exact arbitrary-precision rational arithmetic (up to 1000 digits) for accurate big-number calculations (e.g. `10^50 + 3`).
- **Symbolic CAS:** `simplify`, `expand`, `factor`, `diff`, `integrate`, `taylor`, `limit`, `solve`, `apart`, and `together`.
- **Calculator Modes:** `COMP`, `CMPLX`, `STAT` (1-Var, 2-Var, 7 regressions), `DIST` (Normal, Binomial, Poisson), `BASE-N` (DEC/HEX/BIN/OCT with bitwise ops), `EQN` (2×2–4×4 linear systems & degree 2–4 polynomials), `INEQ`, `MATRIX`, `VECTOR`, and `TABLE`.
- **2D & 3D Graphing:** Interactive 2D function, parametric, and polar plots (pan, zoom, trace, zero detection) and an offline Three.js WebGL 3D surface plotter with a native Canvas fallback.
- **Number Properties Tool:** Checks 69 mathematical, prime, divisor-sum, figurate, sequence, digit, binary, and floating-point properties for any number or expression.
- **Offline Reference Suite:** 47 CODATA scientific constants, 12-category unit converter + 40 metric conversions, 118-element IUPAC periodic table, molar mass calculator, chemical equation balancer, formulas guide, calculation history, memory variable inspector, and 10 themes.
- **Private & Offline:** Zero permissions, no ads, no trackers, works completely offline.

## Requirements

- Android 5.0+ (API 21)

## Building

```bash
./gradlew :engine:test
./gradlew :app:assembleRelease
```

The unsigned release APK is output to `app/build/outputs/apk/release/app-release-unsigned.apk`.


⚠️ **It must be signed with your own keystore before it can be installed on a device.**


## License

GNU General Public License v3.0 (GPL-3.0) — see [LICENSE](LICENSE).




## Liked the project?
Donate to my at


▪ bch:-


bitcoincash:qzla6x8zprejnj2z4xyll78l7a0fccn2svxvwhg02q


▪ btc:-


bitcoin:bc1qvcyuhzwds0kn8prmd86jthw85mlqyevam8mdv9
