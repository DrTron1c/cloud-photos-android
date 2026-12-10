package io.github.drtron1c.cloudphotos.ai

/**
 * The exact model files the app downloads, pinned by revision and checksum. The CI tests
 * download these same files and fail if anything about them changes.
 */
object FacePins {
    /** YuNet face detector (MIT licence), OpenCV model zoo. */
    const val DET_REPO = "opencv/face_detection_yunet"
    const val DET_REV = "3cc26e7f1014a5ee5d74a42acee58bafc9d0a310"
    const val DET_FILE = "face_detection_yunet_2023mar.onnx"
    const val DET_SIZE = 232_589L
    const val DET_SHA = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"

    /** SFace face recogniser (Apache 2.0), 8-bit version: same matches as full size, a quarter of the download. */
    const val REC_REPO = "opencv/face_recognition_sface"
    const val REC_REV = "3d7082438a6e4551e840c9b2bb60b71e8da4b524"
    const val REC_FILE = "face_recognition_sface_2021dec_int8.onnx"
    const val REC_SIZE = 9_896_933L
    const val REC_SHA = "2b0e941e6f16cc048c20aee0c8e31f569118f65d702914540f7bfdc14048d78a"
}

object TextPins {
    /** PaddleOCR PP-OCRv4 mobile models (Apache 2.0) as converted by RapidOCR. */
    const val REPO = "SWHL/RapidOCR"
    const val REV = "1cfba2e90fc938db55889873735088de210cc173"
    const val DET_FILE = "PP-OCRv4/ch_PP-OCRv4_det_infer.onnx"
    const val DET_SIZE = 4_745_517L
    const val DET_SHA = "d2a7720d45a54257208b1e13e36a8479894cb74155a5efe29462512d42f49da9"
    const val REC_FILE = "PP-OCRv4/ch_PP-OCRv4_rec_infer.onnx"
    const val REC_SIZE = 10_857_958L
    const val REC_SHA = "48fc40f24f6d2a207a2b1091d3437eb3cc3eb6b676dc3ef9c37384005483683b"
}

object SubjectPins {
    /** BRIA's RMBG-1.4 background remover, 8-bit ONNX (BRIA's RMBG licence: free for non-commercial use). */
    const val REPO = "briaai/RMBG-1.4"
    const val REV = "36193ca99011a46a75e1862696b5a5a30ca25527"
    const val FILE = "onnx/model_quantized.onnx"
    const val SIZE = 44_403_226L
    const val EXACT = true
    const val SHA = "a6648479275dfd0ede0f3a8abc20aa5c437b394681b05e5af6d268250aaf40f3"
}

object InpaintPins {
    /** Picsart's MI-GAN (512, Places2) as an ONNX pipeline that crops, resizes and blends itself (MIT). */
    const val REPO = "andraniksargsyan/migan"
    const val REV = "1538c135034b8cfe7a8472f34d09c8a5a45b17a7"
    const val FILE = "migan_pipeline_v2.onnx"
    const val SIZE = 28_079_181L
    const val EXACT = true
    const val SHA = "6f1f3530a1a2324b19752018ce756088b07973cda8d7d890034ace5c8a48c40b"
}

object DepthPins {
    /**
     * Depth Anything V2 Small (Apache 2.0), for Spatial Scene. The full-precision file: the 8-bit
     * one uses an operation ONNX Runtime can't run on phones (ConvInteger with signed weights).
     */
    const val REPO = "onnx-community/depth-anything-v2-small"
    const val REV = "f7421df0cc30f121782ab050d42f0a423291dcde"
    const val FILE = "onnx/model.onnx"
    /** About 99.1 MB (Hugging Face shows it rounded): checked by its fingerprint instead. */
    const val SIZE = 99_100_000L
    const val EXACT = false
    const val SHA = "afb6a5c28f3b6bf1618c6e43f02073ef9dfdc70e937502d51603e57b0a1df10c"
}
