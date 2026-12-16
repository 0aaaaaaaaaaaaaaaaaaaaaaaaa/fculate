package com.fculate.engine

/** Any value produced by evaluating an expression. */
sealed class Value {
    data class Scalar(val n: Num) : Value()

    data class Matrix(val rows: Int, val cols: Int, val data: List<Num>) : Value() {
        init { require(data.size == rows * cols) }
        operator fun get(r: Int, c: Int) = data[r * cols + c]

        companion object {
            fun build(rows: Int, cols: Int, f: (Int, Int) -> Num) =
                Matrix(rows, cols, List(rows * cols) { f(it / cols, it % cols) })

            fun identity(n: Int) = build(n, n) { r, c -> if (r == c) Num.ONE else Num.ZERO }
        }
    }

    data class Vector(val data: List<Num>) : Value() {
        val dim get() = data.size
    }

    /** Multi-valued results such as Pol()/Rec() output (r, θ) or (x, y). */
    data class Tuple(val labels: List<String>, val values: List<Num>) : Value()

    fun scalar(): Num = (this as? Scalar)?.n ?: throw CalcException(CalcError.ARGUMENT)
}

fun Num.v() = Value.Scalar(this)

/** Matrix and vector algebra used by MATRIX/VECTOR modes and by the equation solver. */
object LinAlg {

    fun add(a: Value.Matrix, b: Value.Matrix, sign: Int = 1): Value.Matrix {
        if (a.rows != b.rows || a.cols != b.cols) throw CalcException(CalcError.DIMENSION)
        return Value.Matrix(a.rows, a.cols, a.data.indices.map { if (sign > 0) a.data[it] + b.data[it] else a.data[it] - b.data[it] })
    }

    fun mul(a: Value.Matrix, b: Value.Matrix): Value.Matrix {
        if (a.cols != b.rows) throw CalcException(CalcError.DIMENSION)
        return Value.Matrix.build(a.rows, b.cols) { r, c ->
            var s = Num.ZERO
            for (k in 0 until a.cols) s += a[r, k] * b[k, c]
            s
        }
    }

    fun scale(a: Value.Matrix, k: Num) = Value.Matrix(a.rows, a.cols, a.data.map { it * k })

    fun transpose(a: Value.Matrix) = Value.Matrix.build(a.cols, a.rows) { r, c -> a[c, r] }

    fun det(a: Value.Matrix): Num {
        if (a.rows != a.cols) throw CalcException(CalcError.DIMENSION)
        val n = a.rows
        val m = Array(n) { r -> Array(n) { c -> a[r, c] } }
        var det = Num.ONE
        for (col in 0 until n) {
            var pivot = -1
            var best = 0.0
            for (r in col until n) {
                val v = m[r][col].abs
                if (v > best) { best = v; pivot = r }
            }
            if (pivot < 0 || best == 0.0) return Num.ZERO
            if (pivot != col) {
                val t = m[pivot]; m[pivot] = m[col]; m[col] = t
                det = -det
            }
            det *= m[col][col]
            for (r in col + 1 until n) {
                val f = m[r][col] / m[col][col]
                if (f.isZero) continue
                for (c in col until n) m[r][c] = m[r][c] - f * m[col][c]
            }
        }
        return det.cleaned()
    }

    fun inverse(a: Value.Matrix): Value.Matrix {
        if (a.rows != a.cols) throw CalcException(CalcError.DIMENSION)
        val n = a.rows
        val m = Array(n) { r -> Array(2 * n) { c -> if (c < n) a[r, c] else if (c - n == r) Num.ONE else Num.ZERO } }
        for (col in 0 until n) {
            var pivot = -1
            var best = 0.0
            for (r in col until n) {
                val v = m[r][col].abs
                if (v > best) { best = v; pivot = r }
            }
            if (pivot < 0 || best < 1e-300) throw CalcException(CalcError.MATH)
            val t = m[pivot]; m[pivot] = m[col]; m[col] = t
            val p = m[col][col]
            for (c in 0 until 2 * n) m[col][c] = m[col][c] / p
            for (r in 0 until n) {
                if (r == col) continue
                val f = m[r][col]
                if (f.isZero) continue
                for (c in 0 until 2 * n) m[r][c] = m[r][c] - f * m[col][c]
            }
        }
        return Value.Matrix.build(n, n) { r, c -> m[r][c + n].cleaned() }
    }

    /** Reduced row echelon form (rref) or plain row echelon form (ref). */
    fun echelon(a: Value.Matrix, reduced: Boolean): Value.Matrix {
        val m = Array(a.rows) { r -> Array(a.cols) { c -> a[r, c] } }
        var lead = 0
        for (r in 0 until a.rows) {
            if (lead >= a.cols) break
            var i = r
            while (m[i][lead].abs < 1e-13) {
                i++
                if (i == a.rows) {
                    i = r
                    lead++
                    if (lead == a.cols) return Value.Matrix.build(a.rows, a.cols) { rr, cc -> m[rr][cc].cleaned() }
                }
            }
            val t = m[i]; m[i] = m[r]; m[r] = t
            val lv = m[r][lead]
            for (c in 0 until a.cols) m[r][c] = m[r][c] / lv
            for (k in 0 until a.rows) {
                if (k == r || (!reduced && k < r)) continue
                val f = m[k][lead]
                for (c in 0 until a.cols) m[k][c] = m[k][c] - f * m[r][c]
            }
            lead++
        }
        return Value.Matrix.build(a.rows, a.cols) { rr, cc -> m[rr][cc].cleaned() }
    }

    fun power(a: Value.Matrix, e: Int): Value.Matrix {
        if (a.rows != a.cols) throw CalcException(CalcError.DIMENSION)
        if (e < 0) return power(inverse(a), -e)
        var result = Value.Matrix.identity(a.rows)
        var base = a
        var k = e
        while (k > 0) {
            if (k and 1 == 1) result = mul(result, base)
            base = mul(base, base)
            k = k shr 1
        }
        return result
    }

    /** Solves the linear system A·x = b. Throws INFINITE / NO_SOLUTION when singular. */
    fun solve(a: List<List<Double>>, b: List<Double>): List<Double> {
        val n = b.size
        val m = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) a[r][c] else b[r] } }
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (kotlin.math.abs(m[r][col]) > kotlin.math.abs(m[pivot][col])) pivot = r
            if (kotlin.math.abs(m[pivot][col]) < 1e-12) {
                // Decide between "no solution" and "infinitely many solutions" via rank analysis.
                val ref = echelon(Value.Matrix.build(n, n + 1) { r, c -> Num.real(if (c < n) a[r][c] else b[r]) }, true)
                var inconsistent = false
                for (r in 0 until n) {
                    val allZero = (0 until n).all { ref[r, it].abs < 1e-10 }
                    if (allZero && ref[r, n].abs > 1e-10) inconsistent = true
                }
                throw CalcException(if (inconsistent) CalcError.NO_SOLUTION else CalcError.INFINITE)
            }
            val t = m[pivot]; m[pivot] = m[col]; m[col] = t
            for (r in 0 until n) {
                if (r == col) continue
                val f = m[r][col] / m[col][col]
                for (c in col..n) m[r][c] -= f * m[col][c]
            }
        }
        return List(n) { m[it][n] / m[it][it] }
    }

    fun dot(a: Value.Vector, b: Value.Vector): Num {
        if (a.dim != b.dim) throw CalcException(CalcError.DIMENSION)
        var s = Num.ZERO
        for (i in a.data.indices) s += a.data[i] * b.data[i]
        return s
    }

    fun cross(a: Value.Vector, b: Value.Vector): Value.Vector {
        if (a.dim != b.dim || a.dim !in 2..3) throw CalcException(CalcError.DIMENSION)
        val (a1, a2, a3) = if (a.dim == 3) a.data else a.data + Num.ZERO
        val (b1, b2, b3) = if (b.dim == 3) b.data else b.data + Num.ZERO
        return Value.Vector(listOf(a2 * b3 - a3 * b2, a3 * b1 - a1 * b3, a1 * b2 - a2 * b1))
    }

    fun norm(a: Value.Vector): Num {
        var s = java.math.BigDecimal.ZERO
        for (x in a.data) {
            s = s.add(x.reBig.multiply(x.reBig, BigMath.MC), BigMath.MC)
                .add(x.imBig.multiply(x.imBig, BigMath.MC), BigMath.MC)
        }
        return Num.ofBig(BigMath.sqrt(s, BigMath.MC))
    }
}
