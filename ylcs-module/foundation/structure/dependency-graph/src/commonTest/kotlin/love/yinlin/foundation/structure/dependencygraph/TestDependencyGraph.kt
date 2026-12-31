package love.yinlin.foundation.structure.dependencygraph

import love.yinlin.collection.DependencyAnalyzer
import kotlin.test.*

class TestDependencyGraph {
    private data class Node(val key: String, val requires: List<String> = [])

    @Test
    fun queriesBothDirectionsAndSortsStably() {
        val nodes: List<Node> = [
            Node("app", ["ui", "db", "db", "app"]),
            Node("db", ["clock"]),
            Node("other"),
            Node("ui", ["clock"]),
            Node("clock"),
        ]
        val graph = DependencyGraph(nodes, Node::key, Node::requires)
        assertEquals(["other", "clock", "db", "ui", "app"], graph.topologicalOrder.map(Node::key))
        assertEquals(["ui", "db"], graph.directDependencies("app"))
        assertEquals(["db", "ui"], graph.directDependents("clock"))
        assertEquals(["ui", "db", "clock"], graph.transitiveDependencies("app"))
        assertEquals(["db", "ui", "app"], graph.transitiveDependents("clock"))
        assertTrue(graph.transitiveDependencies("missing").isEmpty())
        assertEquals(nodes.first(), graph["app"])
        assertTrue("app" in graph)
    }

    @Test
    fun retainsDuplicateKeyAndErrorSemanticsForExistingCallers() {
        val analyzer = DependencyAnalyzer([Node("a", ["missing"]), Node("b"), Node("a", ["b"])], Node::key, Node::requires)
        assertEquals(["b", "a"], analyzer.result.map(Node::key))
        assertEquals(["a", "b"], analyzer.dependenciesMap.keys.toList())
        val unknown = assertFailsWith<DependencyAnalyzer.UnknownDependencyError> {
            DependencyGraph([Node("a", ["missing"])], Node::key, Node::requires)
        }
        assertEquals("a", unknown.key)
        assertEquals("a needs an unknown dependency on missing", unknown.message)
        assertFailsWith<DependencyAnalyzer.LoopDependencyError> {
            DependencyGraph([Node("a", ["b"]), Node("b", ["a"])], Node::key, Node::requires)
        }
    }

    @Test
    fun traversesDeepGraphsWithoutRecursion() {
        val count = 10_000
        val graph = DependencyGraph(0 ..< count, { it }, { if (it == 0) [] else [it - 1] })
        assertEquals((0 ..< count).toList(), graph.topologicalOrder)
        assertEquals((count - 2 downTo 0).toList(), graph.transitiveDependencies(count - 1))
        assertEquals((1 ..< count).toList(), graph.transitiveDependents(0))
        assertFailsWith<IndexOutOfBoundsException> { graph.directDependencies(count - 1)[1] }
    }

    @Test
    fun mapsEdgesUsingFirstKeyPositionAndKeepsBreadthFirstOrder() {
        val graph = DependencyGraph(
            [Node("root", ["unknown"]), Node("left", ["leaf"]), Node("leaf"), Node("right", ["leaf"]), Node("root", ["right", "left", "right"])],
            Node::key,
            Node::requires,
        )
        assertEquals(["root", "left", "leaf", "right"], graph.dependenciesMap.keys.toList())
        assertEquals(["right", "left"], graph.dependenciesMap["root"])
        assertEquals(["leaf"], graph.transitiveDependencies("right"))
        assertEquals(["right", "left", "leaf"], graph.transitiveDependencies("root"))
        assertEquals(["left", "right", "root"], graph.transitiveDependents("leaf"))
    }

    @Test
    fun passesThroughSingleEdgePrefixBeforeBreadthFirstTraversal() {
        val graph = DependencyGraph(
            [Node("top", ["a"]), Node("a", ["branch"]), Node("branch", ["right", "left"]),
                Node("left", ["leaf"]), Node("right", ["leaf"]), Node("leaf")],
            Node::key,
            Node::requires,
        )
        assertEquals(["a", "branch", "right", "left", "leaf"], graph.transitiveDependencies("top"))
        assertEquals(["branch", "a", "top"], graph.transitiveDependents("right"))
    }
}
