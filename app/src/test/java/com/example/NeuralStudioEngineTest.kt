package com.example

import com.example.core.database.ModelEntity
import com.example.core.database.NeuralNodeEntity
import com.example.core.database.NodeConnectionEntity
import com.example.engine.agent.AgentDefinitions
import com.example.engine.export.ModelExportEngine
import com.example.engine.neural.GraphEngine
import com.example.engine.optimization.ModelOptimizationEngine
import com.example.engine.transformer.TransformerEngine
import com.example.ui.navigation.StudioScreen
import org.junit.Assert.*
import org.junit.Test

class NeuralStudioEngineTest {

    @Test
    fun all28NavigationScreensAreDistinct() {
        assertEquals(28, StudioScreen.entries.size)
        assertEquals(28, StudioScreen.entries.map { it.route }.distinct().size)
    }

    @Test
    fun all30AgentsAreSeededWithDistinctIdsAndTools() {
        val agents = AgentDefinitions.createAll30Agents()
        assertEquals(30, agents.size)
        assertEquals(30, agents.map { it.id }.distinct().size)
        assertTrue(agents.all { it.permittedToolIds.isNotBlank() && it.systemPrompt.isNotBlank() })
    }

    @Test
    fun graphEngineValidatesPropagatesShapesAndExecutesForwardPass() {
        val nodes = listOf(
            NeuralNodeEntity("n1", "p1", "g", "Tensor Input", "INPUT", "In", 0f, 0f, propertiesJson = """{"features":4}"""),
            NeuralNodeEntity("n2", "p1", "g", "Dense", "NEURAL", "Dense16", 200f, 0f, propertiesJson = """{"units":16}"""),
            NeuralNodeEntity("n3", "p1", "g", "ReLU", "NEURAL", "ReLU", 400f, 0f),
            NeuralNodeEntity("n4", "p1", "g", "Classification", "OUTPUT", "Out3", 600f, 0f, propertiesJson = """{"classes":3}""")
        )
        val conns = listOf(
            NodeConnectionEntity("c1", "p1", "n1", "n2"),
            NodeConnectionEntity("c2", "p1", "n2", "n3"),
            NodeConnectionEntity("c3", "p1", "n3", "n4")
        )
        val validation = GraphEngine.validateGraph(nodes, conns)
        assertTrue(validation.isValid)
        assertEquals(listOf("n1", "n2", "n3", "n4"), validation.orderedNodeIds)
        assertTrue(validation.estimatedParameters > 0L)

        val fwd = GraphEngine.executeForwardPass(nodes, conns, floatArrayOf(0.5f, -0.2f, 0.9f, 0.1f))
        assertTrue(fwd.success)
        assertEquals(3, fwd.finalOutput.size)
        assertEquals(1.0f, fwd.finalOutput.sum(), 0.01f)

        val json = GraphEngine.exportGraphToJson("TestGraph", nodes, conns)
        val (importedNodes, importedConns) = GraphEngine.importGraphFromJson("p1", json)
        assertEquals(4, importedNodes.size)
        assertEquals(3, importedConns.size)

        val laidOut = GraphEngine.autoLayout(nodes, conns, snapGrid = true)
        assertTrue(laidOut[0].posX < laidOut[1].posX && laidOut[1].posX < laidOut[2].posX)

        val cyclic = conns + NodeConnectionEntity("c_cycle", "p1", "n4", "n2")
        val cyclicVal = GraphEngine.validateGraph(nodes, cyclic)
        assertFalse(cyclicVal.isValid)
        assertTrue(cyclicVal.errors.any { it.contains("Cycle", ignoreCase = true) })
    }

    @Test
    fun transformerEngineComputesBudgetAndWarnings() {
        val okBudget = TransformerEngine.estimateBudget(
            hiddenDim = 512, numLayers = 6, numHeads = 8, vocabSize = 32000,
            contextLength = 1024, ffnDim = 1536, precision = "INT8", isMoe = false, expertCount = 1
        )
        assertTrue(okBudget.totalParams > 10_000_000L)
        assertTrue(okBudget.validationWarnings.isEmpty())

        val badBudget = TransformerEngine.estimateBudget(
            hiddenDim = 510, numLayers = 4, numHeads = 8, vocabSize = 32000,
            contextLength = 1024, ffnDim = 1024, precision = "FP32", isMoe = false, expertCount = 1
        )
        assertTrue(badBudget.validationWarnings.isNotEmpty())
    }

    @Test
    fun modelOptimizationEngineReducesSizeAndMeasuresError() {
        val weights = FloatArray(1024) { i -> ((i % 21) - 10) * 0.05f }
        val (_, int8) = ModelOptimizationEngine.optimizeWeights(weights, "INT8")
        assertEquals(4096L, int8.originalBytes)
        assertEquals(1024L, int8.optimizedBytes)
        assertEquals(4.0f, int8.compressionRatio, 0.01f)
        assertTrue(int8.quantizationMse < 0.001f)

        val (_, pruned) = ModelOptimizationEngine.optimizeWeights(weights, "PRUNING_30")
        assertTrue(pruned.prunedZeroCount > 200)
    }

    @Test
    fun exportEngineGatesFormatsByArchitecture() {
        val classifier = ModelEntity(
            id = "m1", projectId = "p1", name = "DenseNet", modelType = "Classification Model",
            family = "Dense MLP", buildMode = "FROM_SCRATCH", parameterCount = 1000L,
            precision = "FP32", architectureId = "a1", configJson = "{}"
        )
        val llm = classifier.copy(id = "m2", name = "NanoLM", modelType = "Language Model", family = "Decoder-Only")
        assertFalse("GGUF" in ModelExportEngine.compatibleFormatsForModel(classifier))
        assertTrue("GGUF" in ModelExportEngine.compatibleFormatsForModel(llm))
        assertTrue("ONNX" in ModelExportEngine.compatibleFormatsForModel(classifier))
    }
}
