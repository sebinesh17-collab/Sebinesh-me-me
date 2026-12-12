package com.example.engine.neural

data class NodeTemplate(
    val nodeType: String,
    val category: String, // INPUT, NEURAL, TRANSFORMER, TRAINING, OUTPUT
    val defaultPropertiesJson: String,
    val defaultInputShape: String,
    val defaultOutputShape: String,
    val description: String
)

object NodeCatalog {
    val allTemplates: List<NodeTemplate> = listOf(
        // INPUT NODES
        NodeTemplate("Text Input", "INPUT", """{"maxTokens":512}""", "[1, S]", "[1, 512]", "Tokenized text input source"),
        NodeTemplate("Image Input", "INPUT", """{"width":224,"height":224,"channels":3}""", "[1, 3, 224, 224]", "[1, 3, 224, 224]", "RGB image tensor input"),
        NodeTemplate("Video Input", "INPUT", """{"frames":16,"width":224,"height":224}""", "[1, 16, 3, 224, 224]", "[1, 16, 3, 224, 224]", "Temporal video clip frames"),
        NodeTemplate("Audio Input", "INPUT", """{"sampleRate":16000,"channels":1}""", "[1, 16000]", "[1, 16000]", "Waveform / spectrogram audio input"),
        NodeTemplate("3D Model Input", "INPUT", """{"points":1024,"coords":3}""", "[1, 1024, 3]", "[1, 1024, 3]", "3D point cloud or mesh vertex tensor"),
        NodeTemplate("CSV Input", "INPUT", """{"features":16}""", "[B, 16]", "[B, 16]", "Tabular CSV feature loader"),
        NodeTemplate("JSON Input", "INPUT", """{"fields":32}""", "[B, 32]", "[B, 32]", "Structured JSON record input"),
        NodeTemplate("PDF Input", "INPUT", """{"pages":10}""", "[B, 512]", "[B, 512]", "Extracted PDF document chunk input"),
        NodeTemplate("Dataset Input", "INPUT", """{"batch":16,"features":64}""", "[16, 64]", "[16, 64]", "Streaming dataset batch source"),
        NodeTemplate("Tensor Input", "INPUT", """{"features":4,"batch":1}""", "[1, 4]", "[1, 4]", "Raw N-dimensional float tensor"),
        NodeTemplate("API Input", "INPUT", """{"endpoint":"https://"}""", "[1, 128]", "[1, 128]", "External REST/WebSocket stream"),
        NodeTemplate("Database Input", "INPUT", """{"table":"dataset_files"}""", "[B, 64]", "[B, 64]", "SQLite / remote DB query source"),
        NodeTemplate("Live Camera Input", "INPUT", """{"width":224,"height":224}""", "[1, 3, 224, 224]", "[1, 3, 224, 224]", "CameraX live frame buffer"),
        NodeTemplate("Microphone Input", "INPUT", """{"sampleRate":16000}""", "[1, 16000]", "[1, 16000]", "Live AudioRecord PCM buffer"),
        NodeTemplate("Custom Input", "INPUT", """{"dim":128}""", "[1, 128]", "[1, 128]", "User-defined custom tensor input"),

        // NEURAL NETWORK NODES
        NodeTemplate("Dense", "NEURAL", """{"units":64,"bias":true}""", "[1, 4]", "[1, 64]", "Fully connected affine projection"),
        NodeTemplate("Linear", "NEURAL", """{"units":128,"bias":true}""", "[1, 64]", "[1, 128]", "Linear matrix multiplication Wx+b"),
        NodeTemplate("Conv1D", "NEURAL", """{"filters":32,"kernel":3,"stride":1}""", "[1, 16, 64]", "[1, 32, 64]", "1D temporal/sequence convolution"),
        NodeTemplate("Conv2D", "NEURAL", """{"filters":32,"kernel":3,"stride":1}""", "[1, 3, 224, 224]", "[1, 32, 222, 222]", "2D spatial convolution"),
        NodeTemplate("Conv3D", "NEURAL", """{"filters":16,"kernel":3}""", "[1, 3, 16, 112, 112]", "[1, 16, 14, 110, 110]", "3D spatio-temporal convolution"),
        NodeTemplate("Max Pooling", "NEURAL", """{"poolSize":2,"stride":2}""", "[1, 32, 222, 222]", "[1, 32, 111, 111]", "Spatial max pooling downsampler"),
        NodeTemplate("Average Pooling", "NEURAL", """{"poolSize":2,"stride":2}""", "[1, 32, 222, 222]", "[1, 32, 111, 111]", "Average pooling layer"),
        NodeTemplate("Flatten", "NEURAL", """{}""", "[1, 32, 111, 111]", "[1, 394272]", "Flattens spatial axes into 1D vector"),
        NodeTemplate("Embedding", "NEURAL", """{"vocab":4096,"dim":128}""", "[1, 64]", "[1, 64, 128]", "Lookup embedding table"),
        NodeTemplate("Dropout", "NEURAL", """{"rate":0.1}""", "[1, 128]", "[1, 128]", "Stochastic regularization dropout"),
        NodeTemplate("Batch Normalization", "NEURAL", """{"eps":1e-5}""", "[1, 64]", "[1, 64]", "Batch-wise mean/variance normalization"),
        NodeTemplate("Layer Normalization", "NEURAL", """{"eps":1e-5}""", "[1, 64]", "[1, 64]", "Feature-wise layer normalization"),
        NodeTemplate("ReLU", "NEURAL", """{}""", "[1, 64]", "[1, 64]", "Rectified Linear Unit activation"),
        NodeTemplate("GELU", "NEURAL", """{"approx":true}""", "[1, 64]", "[1, 64]", "Gaussian Error Linear Unit"),
        NodeTemplate("SiLU", "NEURAL", """{}""", "[1, 64]", "[1, 64]", "Sigmoid Linear Unit (Swish)"),
        NodeTemplate("Softmax", "NEURAL", """{"axis":-1}""", "[1, 10]", "[1, 10]", "Probability distribution normalization"),
        NodeTemplate("Sigmoid", "NEURAL", """{}""", "[1, 64]", "[1, 64]", "Logistic sigmoid squashing"),
        NodeTemplate("Tanh", "NEURAL", """{}""", "[1, 64]", "[1, 64]", "Hyperbolic tangent activation"),
        NodeTemplate("Residual Connection", "NEURAL", """{"scale":1.0}""", "[1, 64]", "[1, 64]", "Skip addition x + f(x)"),
        NodeTemplate("Attention", "NEURAL", """{"dim":128}""", "[1, 64, 128]", "[1, 64, 128]", "Scaled dot-product attention"),
        NodeTemplate("Cross Attention", "NEURAL", """{"heads":4,"dim":128}""", "[1, 64, 128]", "[1, 64, 128]", "Query-Key-Value cross-modal attention"),
        NodeTemplate("Multi-Head Attention", "NEURAL", """{"heads":8,"dim":256}""", "[1, 64, 256]", "[1, 64, 256]", "Parallel multi-head self-attention"),
        NodeTemplate("LSTM", "NEURAL", """{"units":128}""", "[1, 32, 64]", "[1, 32, 128]", "Long Short-Term Memory recurrent cell"),
        NodeTemplate("GRU", "NEURAL", """{"units":128}""", "[1, 32, 64]", "[1, 32, 128]", "Gated Recurrent Unit"),
        NodeTemplate("RNN", "NEURAL", """{"units":64}""", "[1, 32, 64]", "[1, 32, 64]", "Elman recurrent layer"),
        NodeTemplate("Custom Layer", "NEURAL", """{"units":64}""", "[1, 64]", "[1, 64]", "Custom parameterized tensor operator"),

        // TRANSFORMER NODES
        NodeTemplate("Tokenizer", "TRANSFORMER", """{"vocab":32000,"mode":"BPE"}""", "[1, text]", "[1, 128]", "Subword BPE/WordPiece tokenizer"),
        NodeTemplate("Token Embedding", "TRANSFORMER", """{"vocab":32000,"dim":512}""", "[1, 128]", "[1, 128, 512]", "Transformer token embedding matrix"),
        NodeTemplate("Positional Encoding", "TRANSFORMER", """{"maxLen":2048,"dim":512}""", "[1, 128, 512]", "[1, 128, 512]", "Sinusoidal/learned positional bias"),
        NodeTemplate("Rotary Positional Embedding", "TRANSFORMER", """{"theta":10000,"dim":512}""", "[1, 128, 512]", "[1, 128, 512]", "RoPE complex rotation embedding"),
        NodeTemplate("Self Attention", "TRANSFORMER", """{"heads":8,"dim":512}""", "[1, 128, 512]", "[1, 128, 512]", "Causal/bidirectional self-attention"),
        NodeTemplate("Feed Forward", "TRANSFORMER", """{"ffnDim":1536,"act":"SwiGLU"}""", "[1, 128, 512]", "[1, 128, 512]", "Transformer MLP block"),
        NodeTemplate("RMSNorm", "TRANSFORMER", """{"eps":1e-6}""", "[1, 128, 512]", "[1, 128, 512]", "Root Mean Square layer norm"),
        NodeTemplate("LayerNorm", "TRANSFORMER", """{"eps":1e-5}""", "[1, 128, 512]", "[1, 128, 512]", "Standard Transformer LayerNorm"),
        NodeTemplate("Transformer Encoder", "TRANSFORMER", """{"layers":6,"heads":8,"dim":512}""", "[1, 128, 512]", "[1, 128, 512]", "Stacked bidirectional encoder block"),
        NodeTemplate("Transformer Decoder", "TRANSFORMER", """{"layers":6,"heads":8,"dim":512}""", "[1, 128, 512]", "[1, 128, 512]", "Autoregressive causal decoder block"),
        NodeTemplate("KV Cache", "TRANSFORMER", """{"maxSeq":2048,"precision":"FP16"}""", "[1, 128, 512]", "[1, 128, 512]", "Key-Value attention state cache"),
        NodeTemplate("MoE Router", "TRANSFORMER", """{"experts":8,"topK":2}""", "[1, 128, 512]", "[1, 128, 512]", "Sparse Mixture-of-Experts gating router"),
        NodeTemplate("Expert Layer", "TRANSFORMER", """{"ffnDim":2048}""", "[1, 128, 512]", "[1, 128, 512]", "Routed MoE expert FFN sub-network"),
        NodeTemplate("Output Projection", "TRANSFORMER", """{"vocab":32000}""", "[1, 128, 512]", "[1, 128, 32000]", "Unembedding logits projection"),
        NodeTemplate("Language Head", "TRANSFORMER", """{"vocab":32000}""", "[1, 128, 512]", "[1, 128, 32000]", "Causal LM next-token head"),

        // TRAINING NODES
        NodeTemplate("Dataset Loader", "TRAINING", """{"batchSize":16,"shuffle":true}""", "[N, D]", "[16, D]", "Chunked training batch iterator"),
        NodeTemplate("Data Cleaning", "TRAINING", """{"dropCorrupt":true}""", "[N, D]", "[N, D]", "Removes corrupt/duplicate samples"),
        NodeTemplate("Data Augmentation", "TRAINING", """{"flip":true,"jitter":0.1}""", "[16, D]", "[16, D]", "On-the-fly sample augmentation"),
        NodeTemplate("Tokenization", "TRAINING", """{"maxLen":256}""", "[16, text]", "[16, 256]", "Batch text tokenization"),
        NodeTemplate("Batching", "TRAINING", """{"batchSize":16}""", "[1, D]", "[16, D]", "Dynamic batch collator"),
        NodeTemplate("Optimizer", "TRAINING", """{"type":"AdamW","lr":0.001}""", "[P]", "[P]", "AdamW / SGD weight updater"),
        NodeTemplate("Loss Function", "TRAINING", """{"type":"CrossEntropy"}""", "[16, C]", "[1]", "Differentiable training objective"),
        NodeTemplate("Learning Rate Scheduler", "TRAINING", """{"type":"Cosine","warmup":100}""", "[1]", "[1]", "Cosine / linear LR decay"),
        NodeTemplate("Gradient Calculation", "TRAINING", """{}""", "[1]", "[P]", "Reverse-mode autograd pass"),
        NodeTemplate("Gradient Clipping", "TRAINING", """{"maxNorm":1.0}""", "[P]", "[P]", "Global L2 gradient norm clipping"),
        NodeTemplate("Gradient Accumulation", "TRAINING", """{"steps":4}""", "[P]", "[P]", "Micro-batch gradient accumulator"),
        NodeTemplate("Backpropagation", "TRAINING", """{}""", "[1]", "[P]", "Updates layer weights & biases"),
        NodeTemplate("Checkpoint", "TRAINING", """{"everyEpochs":2}""", "[P]", "[P]", "Saves verifiable checkpoint weights"),
        NodeTemplate("Validation", "TRAINING", """{"split":0.1}""", "[16, C]", "[1]", "Computes holdout validation metrics"),
        NodeTemplate("Evaluation", "TRAINING", """{"metrics":"Acc,F1"}""", "[16, C]", "[4]", "Full test suite benchmark"),
        NodeTemplate("Fine-Tuning", "TRAINING", """{"freezeBase":false}""", "[P]", "[P]", "Supervised fine-tuning pipeline"),
        NodeTemplate("LoRA", "TRAINING", """{"rank":8,"alpha":16}""", "[1, 512]", "[1, 512]", "Low-Rank Adaptation adapter"),
        NodeTemplate("QLoRA", "TRAINING", """{"rank":8,"bits":4}""", "[1, 512]", "[1, 512]", "4-bit quantized LoRA tuning"),
        NodeTemplate("Distillation", "TRAINING", """{"temp":2.0,"alpha":0.5}""", "[16, C]", "[1]", "Teacher-student KL distillation"),

        // OUTPUT NODES
        NodeTemplate("Text Output", "OUTPUT", """{"maxTokens":512}""", "[1, 128, 32000]", "[text]", "Decoded text generation sink"),
        NodeTemplate("Image Output", "OUTPUT", """{"format":"PNG"}""", "[1, 3, 256, 256]", "[image]", "Decoded image bitmap output"),
        NodeTemplate("Audio Output", "OUTPUT", """{"sampleRate":16000}""", "[1, 16000]", "[audio]", "Synthesized audio waveform output"),
        NodeTemplate("Video Output", "OUTPUT", """{"fps":24}""", "[1, 16, 3, 224, 224]", "[video]", "Rendered video frame sequence"),
        NodeTemplate("3D Output", "OUTPUT", """{"format":"OBJ"}""", "[1, 1024, 3]", "[mesh]", "3D mesh / point cloud output"),
        NodeTemplate("Classification", "OUTPUT", """{"classes":3}""", "[1, 64]", "[1, 3]", "Argmax class probability output"),
        NodeTemplate("Prediction", "OUTPUT", """{"targets":1}""", "[1, 64]", "[1, 1]", "Continuous regression output"),
        NodeTemplate("Embeddings", "OUTPUT", """{"normalize":true}""", "[1, 128]", "[1, 128]", "L2-normalized embedding vector"),
        NodeTemplate("ONNX Export", "OUTPUT", """{"opset":17}""", "[P]", "[onnx]", "Exports graph to .onnx protobuf"),
        NodeTemplate("GGUF Export", "OUTPUT", """{"quant":"Q4_K_M"}""", "[P]", "[gguf]", "Exports transformer to .gguf"),
        NodeTemplate("LiteRT Export", "OUTPUT", """{"quant":"INT8"}""", "[P]", "[tflite]", "Exports graph to LiteRT mobile bundle"),
        NodeTemplate("Hugging Face Export", "OUTPUT", """{"private":true}""", "[P]", "[hf_repo]", "Packages model card & safetensors")
    )

    val categories: List<String> = listOf("INPUT", "NEURAL", "TRANSFORMER", "TRAINING", "OUTPUT")

    fun findTemplate(nodeType: String): NodeTemplate? =
        allTemplates.firstOrNull { it.nodeType.equals(nodeType, ignoreCase = true) }
}
