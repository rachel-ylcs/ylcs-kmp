@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.browser

import love.yinlin.web.html.*
import love.yinlin.web.member
import love.yinlin.web.numberOrNull
import org.w3c.performance.Performance
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js
import kotlin.test.Test
import kotlin.test.assertEquals

/** Headless browser microbenchmarks. Results are emitted in the test report. */
class BrowserBenchmark {
    @Test
    fun measuresHtmlAndInterop() {
        val fixture = htmlFragment {
            ul {
                repeat(Nodes) { index ->
                    li {
                        data("index", index.toString())
                        text("row & $index")
                    }
                }
            }
        }
        val expectedLength = renderNative(Nodes).length
        assertEquals(renderNative(Nodes), fixture.render())
        val clock = checkNotNull(Browser.performance)
        measure("HTML DSL build and serialize", expectedLength, clock) {
            htmlString {
                ul {
                    repeat(Nodes) { index ->
                        li {
                            data("index", index.toString())
                            text("row & $index")
                        }
                    }
                }
            }.length
        }
        measure("HTML DSL serialize", expectedLength, clock) { fixture.render().length }
        measure("native equivalent serialize", expectedLength, clock) { renderNative(Nodes).length }
        measure("HTML DSL detached DOM", Nodes, clock) { checkNotNull(fixture.createDom().firstElementChild).childElementCount }
        measure("native detached DOM", Nodes, clock) { renderNativeDom(Nodes) }
        val root = checkNotNull(fixture.createDom().firstElementChild)
        measure("typed DOM count", Nodes, clock) { root.childElementCount }
        measure("dynamic DOM count", Nodes, clock) { checkNotNull(root.member("childElementCount")?.numberOrNull()).toInt() }
    }

    private fun measure(name: String, expected: Int, clock: Performance, block: () -> Int) {
        val repetitions = if (name.endsWith("count")) 10_000 else 300
        var checksum = 0
        repeat(2) { repeat(repetitions) { checksum += block() } }
        val samples = DoubleArray(5) {
            val start = clock.now()
            repeat(repetitions) { checksum += block() }
            (clock.now() - start) * 1000 / repetitions
        }
        assertEquals(expected * repetitions * 7, checksum)
        samples.sort()
        println("$name: ${samples[2]} us/op (median, $repetitions repetitions per sample)")
    }

    private companion object {
        const val Nodes = 64
    }
}

private fun renderNative(count: Int): String = js("""
    {
        let output = '<ul>';
        for (let i = 0; i < count; i++) output += '<li data-index="' + i + '">row &amp; ' + i + '</li>';
        return output + '</ul>';
    }
""")

private fun renderNativeDom(count: Int): Int = js("""
    {
        const root = document.createElement('ul');
        for (let i = 0; i < count; i++) {
            const item = document.createElement('li');
            item.setAttribute('data-index', String(i));
            item.appendChild(document.createTextNode('row & ' + i));
            root.appendChild(item);
        }
        return root.childElementCount;
    }
""")
