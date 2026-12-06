package app.corridacerta.dados

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Prepara a foto do perfil no próprio celular: recorte quadrado no centro,
 * 256x256, JPEG ~85%. Sai com 15–40 KB, longe do limite do servidor (300 KB),
 * e sem os metadados da câmera (localização inclusa), porque é redesenhada.
 */
object Fotos {
    const val LADO = 256

    suspend fun prepararParaPerfil(contexto: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val cr = contexto.contentResolver
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, limites) }
        require(limites.outWidth > 0 && limites.outHeight > 0) { "não é uma imagem" }
        var amostra = 1
        while (min(limites.outWidth, limites.outHeight) / (amostra * 2) >= LADO) amostra *= 2
        val bruta = cr.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra }) }
            ?: error("não deu para ler a imagem")
        val girada = girarConformeExif(bruta, cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) })
        val lado = min(girada.width, girada.height)
        val quadrada = Bitmap.createBitmap(girada, (girada.width - lado) / 2, (girada.height - lado) / 2, lado, lado)
        val final = quadrada.scale(LADO, LADO)
        ByteArrayOutputStream().use { saida ->
            final.compress(Bitmap.CompressFormat.JPEG, 85, saida)
            saida.toByteArray()
        }
    }

    private fun girarConformeExif(b: Bitmap, orientacao: Int?): Bitmap {
        val graus = when (orientacao) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return b
        }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(graus) }, true)
    }

}
