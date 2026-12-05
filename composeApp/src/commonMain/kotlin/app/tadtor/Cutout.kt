package app.tadtor

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

// Background removal uses ISNet (Apache-2.0), fetched the first time someone uses it.
const val CUTOUT_MODEL_URL = "https://github.com/danielgatis/rembg/releases/download/v0.0.0/isnet-general-use.onnx"

fun cutoutModelPath(): String = Path(appDataDir(), "models", "isnet-general-use.onnx").toString()

fun cutoutModelReady(): Boolean = SystemFileSystem.exists(Path(cutoutModelPath()))
