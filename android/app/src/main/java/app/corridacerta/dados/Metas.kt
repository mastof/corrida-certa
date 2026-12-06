package app.corridacerta.dados

/**
 * Metas de lucro do dia, da semana e do mês. A pessoa diz quanto quer por dia
 * e quantos dias roda por semana; a semana e o mês saem da conta. Quem quiser
 * marca "valor diferente" e escreve cada uma.
 */
data class MetasCalculadas(val dia: Double?, val semana: Double?, val mes: Double?) {
    fun de(p: Periodo): Double? = when (p) { Periodo.Hoje -> dia; Periodo.Semana -> semana; Periodo.Mes -> mes }
}

object Metas {
    /** Semanas num mês (30 dias ÷ 7). */
    const val SEMANAS_NO_MES = 30.0 / 7

    fun semanaDoDia(dia: Double, dias: Int) = dia * dias
    fun mesDoDia(dia: Double, dias: Int) = dia * dias * SEMANAS_NO_MES

    /** Meta diária, vinda da nova (metaDia) ou convertida da antiga (metaLucro + período). */
    fun diaria(v: Veiculo): Double? = v.metaDia ?: v.metaLucro?.let { m ->
        when (v.metaPeriodo) {
            Periodo.Hoje -> m
            Periodo.Semana -> m / v.diasPorSemana
            Periodo.Mes -> m / (v.diasPorSemana * SEMANAS_NO_MES)
        }
    }

    /**
     * Metas do dia, semana e mês. Metas separadas são do Pro: sem Pro
     * ([separadasLiberadas] falso), voltam a sair da meta por dia (ESCOPO M-E),
     * mas o que a pessoa digitou fica guardado para quando voltar.
     */
    fun de(v: Veiculo, separadasLiberadas: Boolean = true): MetasCalculadas {
        val dia = diaria(v)?.takeIf { it > 0 }
        if (v.metasSeparadas && separadasLiberadas) {
            return MetasCalculadas(dia, v.metaSemanaPropria?.takeIf { it > 0 }, v.metaMesPropria?.takeIf { it > 0 })
        }
        return MetasCalculadas(dia, dia?.let { semanaDoDia(it, v.diasPorSemana) }, dia?.let { mesDoDia(it, v.diasPorSemana) })
    }
}
