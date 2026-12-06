package app.corridacerta.ui.telas.corridas

import androidx.annotation.DrawableRes
import app.corridacerta.R
import app.corridacerta.dados.Sinal

/** Polegar para cima (compensa), mão aberta (avaliar) e polegar para baixo (não compensa). */
@DrawableRes
fun iconeDoSinal(s: Sinal): Int = when (s) {
    Sinal.Compensou -> R.drawable.sinal_compensa
    Sinal.Perto -> R.drawable.sinal_avaliar
    Sinal.NaoCompensou -> R.drawable.sinal_nao
}
