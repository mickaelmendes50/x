package br.ufg.akcit.smartglasses.voice

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.Model

class VoskModelManager(private val context: Context) {

  private val tag = "VoskModelManager"
  private var loadedModel: Model? = null

  suspend fun getOrInitModel(assetModelName: String = "model-pt"): Model =
      withContext(Dispatchers.IO) {
        loadedModel?.let { return@withContext it }

        val targetDir = File(context.filesDir, assetModelName)
        val markerFile = File(targetDir, "final.mdl")

        if (!targetDir.exists() || !markerFile.exists()) {
          Log.d(tag, "Extracting Vosk model from assets/$assetModelName to ${targetDir.absolutePath}")
          targetDir.mkdirs()
          copyAssetFolder(context.assets, assetModelName, targetDir)
        }

        Log.d(tag, "Loading Vosk Model from ${targetDir.absolutePath}")
        val model = Model(targetDir.absolutePath)
        loadedModel = model
        model
      }

  private fun copyAssetFolder(assetManager: AssetManager, fromAssetPath: String, toDir: File) {
    val files = assetManager.list(fromAssetPath) ?: return
    if (!toDir.exists()) {
      toDir.mkdirs()
    }

    for (file in files) {
      val subAssetPath = if (fromAssetPath.isEmpty()) file else "$fromAssetPath/$file"
      val subDest = File(toDir, file)
      val subList = assetManager.list(subAssetPath)
      if (subList != null && subList.isNotEmpty()) {
        copyAssetFolder(assetManager, subAssetPath, subDest)
      } else {
        copyAssetFile(assetManager, subAssetPath, subDest)
      }
    }
  }

  private fun copyAssetFile(assetManager: AssetManager, assetFilePath: String, toFile: File) {
    if (toFile.exists() && toFile.length() > 0) return
    var input: InputStream? = null
    var output: OutputStream? = null
    try {
      input = assetManager.open(assetFilePath)
      output = FileOutputStream(toFile)
      val buffer = ByteArray(8192)
      var read: Int
      while (input.read(buffer).also { read = it } != -1) {
        output.write(buffer, 0, read)
      }
      output.flush()
    } finally {
      input?.close()
      output?.close()
    }
  }
}
