package app.corridacerta.ui.mapa

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.corridacerta.ui.tema.CorridaCores

/**
 * Estilo do mapa feito com os tokens do design (asfalto à noite, cimento de dia),
 * sobre os vetores gratuitos do OpenFreeMap (esquema OpenMapTiles, dados OSM).
 * Só o essencial para achar posto: chão, parques, água, quadras, ruas e nomes de rua.
 */
object EstiloMapa {
    const val FONTE_VETORES = "https://tiles.openfreemap.org/planet"
    const val GLIFOS = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"
    const val CREDITO = "© OpenMapTiles © OpenStreetMap"

    private fun hex(c: Color): String = "#%06X".format(c.toArgb() and 0xFFFFFF)

    /** Mistura `c` com `fundo` (0 = só fundo, 1 = só c). */
    private fun misturar(c: Color, fundo: Color, t: Float) = Color(
        red = fundo.red + (c.red - fundo.red) * t,
        green = fundo.green + (c.green - fundo.green) * t,
        blue = fundo.blue + (c.blue - fundo.blue) * t,
    )

    fun json(cores: CorridaCores): String {
        val chao = hex(cores.rebaixo)
        val rua = hex(cores.superficie)
        val ruaBorda = hex(misturar(cores.tinta, cores.rebaixo, if (cores.escuro) 0.10f else 0.14f))
        val quadra = hex(misturar(cores.tinta, cores.rebaixo, 0.05f))
        val parque = hex(misturar(cores.ok, cores.rebaixo, 0.10f))
        val agua = hex(misturar(cores.info, cores.rebaixo, 0.22f))
        val texto = hex(cores.tinta2)
        val halo = hex(cores.rebaixo)
        val largura = """["interpolate",["exponential",1.5],["zoom"],12,%s,18,%s]"""
        fun linhaRua(id: String, classes: String, w12: Double, w18: Double, cor: String, extra: Double = 0.0) = """
            {"id":"$id","type":"line","source":"omt","source-layer":"transportation",
             "filter":["match",["get","class"],[$classes],true,false],
             "layout":{"line-cap":"round","line-join":"round"},
             "paint":{"line-color":"$cor","line-width":${largura.format(w12 + extra, w18 + extra)}}}"""
        val principais = "\"motorway\",\"trunk\",\"primary\""
        val medias = "\"secondary\",\"tertiary\""
        val locais = "\"minor\",\"service\",\"street\",\"residential\",\"unclassified\""
        return """
        {"version":8,"name":"Corrida Certa ${if (cores.escuro) "noite" else "dia"}",
         "glyphs":"$GLIFOS",
         "sources":{"omt":{"type":"vector","url":"$FONTE_VETORES","attribution":"$CREDITO"}},
         "layers":[
          {"id":"chao","type":"background","paint":{"background-color":"$chao"}},
          {"id":"parque","type":"fill","source":"omt","source-layer":"park","paint":{"fill-color":"$parque"}},
          {"id":"verde","type":"fill","source":"omt","source-layer":"landcover","filter":["match",["get","class"],["grass","wood"],true,false],"paint":{"fill-color":"$parque"}},
          {"id":"agua","type":"fill","source":"omt","source-layer":"water","paint":{"fill-color":"$agua"}},
          {"id":"quadras","type":"fill","source":"omt","source-layer":"building","minzoom":14,"paint":{"fill-color":"$quadra"}},
          ${linhaRua("rua-local-borda", locais, 1.0, 14.0, ruaBorda, 1.5)},
          ${linhaRua("rua-media-borda", medias, 2.0, 20.0, ruaBorda, 1.5)},
          ${linhaRua("rua-principal-borda", principais, 3.0, 26.0, ruaBorda, 1.5)},
          ${linhaRua("rua-local", locais, 1.0, 14.0, rua)},
          ${linhaRua("rua-media", medias, 2.0, 20.0, rua)},
          ${linhaRua("rua-principal", principais, 3.0, 26.0, rua)},
          {"id":"nome-rua","type":"symbol","source":"omt","source-layer":"transportation_name","minzoom":14,
           "layout":{"symbol-placement":"line","text-field":["coalesce",["get","name:pt"],["get","name"]],
                     "text-font":["Noto Sans Regular"],"text-size":12},
           "paint":{"text-color":"$texto","text-halo-color":"$halo","text-halo-width":1.5}},
          {"id":"bairro","type":"symbol","source":"omt","source-layer":"place","filter":["match",["get","class"],["suburb","neighbourhood","quarter"],true,false],
           "layout":{"text-field":["coalesce",["get","name:pt"],["get","name"]],"text-font":["Noto Sans Bold"],"text-size":13,"text-transform":"uppercase","text-letter-spacing":0.06},
           "paint":{"text-color":"$texto","text-halo-color":"$halo","text-halo-width":1.5}}
         ]}
        """.trimIndent()
    }
}
