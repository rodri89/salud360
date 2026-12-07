package com.salud360.core.data.odontologia

import kotlin.math.absoluteValue

// Montos del trabajo realizado leídos de la web (spec 102, RF-44, RF-44b). La web los guarda con dos decimales y signo; la
// API los manda como texto («1500.50», «-250.50») y acá se pasan a centavos exactos (Long), sin Double, para que el saldo no
// pierda precisión. El saldo es el de la 101 (`conSaldos`) sobre centavos.

private val MONTO = Regex("""([+-]?)(\d{1,15})(?:\.(\d{1,2}))?""")

/** «1500.50» → 150050, «-250.50» → -25050, «100» → 10000; `null` si no es un monto con hasta dos decimales. */
fun centavosDeLaWeb(texto: String?): Long? {
    val m = MONTO.matchEntire(texto?.trim().orEmpty()) ?: return null
    val (signo, enteros, decimales) = m.destructured
    val centavos = enteros.toLong() * 100 + decimales.padEnd(2, '0').toLong()
    return if (signo == "-") -centavos else centavos
}

/** RF-44b: dos decimales, coma decimal, sin separador de miles y el menos adelante: «1500,00», «-250,50». */
fun montoParaMostrar(centavos: Long): String {
    val abs = centavos.absoluteValue
    val texto = "${abs / 100},${(abs % 100).toString().padStart(2, '0')}"
    return if (centavos < 0) "-$texto" else texto
}

/**
 * Una fila del trabajo realizado de la web con sus montos en centavos, su id propio y, como orden de carga, el id de la web
 * (orden de alta, RF-44). `null` si la fecha o un monto no se entienden: no se inventa un valor.
 */
fun trabajoRealizadoDeLaWeb(remotoId: Long, fecha: String?, texto: String, debe: String, haber: String): TrabajoRealizado? {
    val dia = diaDeLaWeb(fecha) ?: return null
    val d = centavosDeLaWeb(debe) ?: return null
    val h = centavosDeLaWeb(haber) ?: return null
    return TrabajoRealizado(id = IdsOdontologiaWeb.trabajo(remotoId), fecha = dia, texto = texto, debe = d, haber = h, alta = remotoId)
}
