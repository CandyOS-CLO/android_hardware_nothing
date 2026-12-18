import co.aospa.glyph.data.source.pacedTo
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

fun main() {
    val period = 16.milliseconds
    for (size in listOf(1, 2, 60, 1253, 2000)) {
        val paced = List(size) { it }.pacedTo(period)
        check(paced.first() == 0 && paced.last() == size - 1) { "$size lost an end" }
        check(paced.zipWithNext().all { (a, b) -> b - a in 0..1 }) { "$size skipped a frame" }

        paced.forEachIndexed { index, frame ->
            val drift = index * 16.0 - frame * 1000.0 / 60
            check(abs(drift) < 9) { "$size drifts $drift ms at $index" }
        }
        check(abs(paced.size * 16.0 - size * 1000.0 / 60) <= 8) { "$size ends off its sound" }
    }
    check(emptyList<Int>().pacedTo(period).isEmpty())
    println("PASS: 60Hz animations keep time on 16ms lights, from end to end")
}
