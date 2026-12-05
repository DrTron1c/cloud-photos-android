package io.github.drtron1c.cloudphotos.ai

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Clean Up: fills in what's painted over so it looks like it was never there (MI-GAN), entirely on
 * the device. The pipeline crops round the marked area, works at 512 px and blends the result back,
 * so pictures of any size go in and come out the same size. Plain ARGB pixels in and out.
 */
class InpaintModel(model: File, threads: Int = 4) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val session: OrtSession = env.createSession(model.path, options)

    /**
     * [argb] with the places where [remove] is true filled in. Returns new ARGB pixels (alpha 255),
     * the same size; untouched pixels stay exactly as they were.
     */
    fun fill(argb: IntArray, width: Int, height: Int, remove: BooleanArray): IntArray {
        require(argb.size == width * height && remove.size == width * height)
        val plane = width * height
        val img = ByteBuffer.allocateDirect(3 * plane).order(ByteOrder.nativeOrder())
        for (c in 0 until 3) {
            val shift = 16 - 8 * c
            for (i in 0 until plane) img.put(((argb[i] shr shift) and 0xff).toByte())
        }
        img.rewind()
        // 255 = keep, 0 = fill in.
        val msk = ByteBuffer.allocateDirect(plane).order(ByteOrder.nativeOrder())
        for (i in 0 until plane) msk.put(if (remove[i]) 0 else 255.toByte())
        msk.rewind()
        val names = session.inputNames.toList()
        val imageName = names.firstOrNull { it.contains("image", true) } ?: names[0]
        val maskName = names.firstOrNull { it.contains("mask", true) } ?: names[1]
        OnnxTensor.createTensor(env, img, longArrayOf(1, 3, height.toLong(), width.toLong()), OnnxJavaType.UINT8).use { ti ->
            OnnxTensor.createTensor(env, msk, longArrayOf(1, 1, height.toLong(), width.toLong()), OnnxJavaType.UINT8).use { tm ->
                session.run(mapOf(imageName to ti, maskName to tm)).use { r ->
                    val out = r.get(0) as OnnxTensor
                    val info = out.info as TensorInfo
                    val shape = info.shape
                    val oh = shape[shape.size - 2].toInt()
                    val ow = shape[shape.size - 1].toInt()
                    check(oh == height && ow == width) { "Unexpected output ${shape.joinToString("×")}" }
                    val res = IntArray(plane)
                    if (info.type == OnnxJavaType.UINT8) {
                        val b = out.byteBuffer
                        for (i in 0 until plane) {
                            val rr = b.get(i).toInt() and 0xff
                            val gg = b.get(plane + i).toInt() and 0xff
                            val bb = b.get(2 * plane + i).toInt() and 0xff
                            res[i] = (0xff shl 24) or (rr shl 16) or (gg shl 8) or bb
                        }
                    } else {
                        val f = out.floatBuffer
                        fun px(v: Float) = v.toInt().coerceIn(0, 255)
                        for (i in 0 until plane) {
                            res[i] = (0xff shl 24) or (px(f.get(i)) shl 16) or (px(f.get(plane + i)) shl 8) or px(f.get(2 * plane + i))
                        }
                    }
                    // Only the marked places change.
                    for (i in 0 until plane) if (!remove[i]) res[i] = argb[i] or (0xff shl 24)
                    return res
                }
            }
        }
    }

    fun describe(): String =
        "inpaint in=" + session.inputInfo.entries.joinToString { "${it.key}:${it.value.info}" } +
            " out=" + session.outputInfo.entries.joinToString { "${it.key}:${it.value.info}" }

    override fun close() {
        session.close()
        options.close()
    }
}
