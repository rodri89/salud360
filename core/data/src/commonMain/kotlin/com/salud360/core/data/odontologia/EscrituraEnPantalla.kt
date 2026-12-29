package com.salud360.core.data.odontologia

// Lo que la pantalla de odontología decide con la escritura (spec 104, RF-1, RF-3, RF-30, RF-51). Puro: lo usan el módulo de
// odontología (qué sección se edita, el estado de cada dato) y `features/hc` (la cabecera de la consulta).

/** Las secciones que escriben (la app y la web) y cuántos envíos faltan de toda la HC del paciente (RF-30). */
data class EstadoDeEscrituraHc(val secciones: List<String> = emptyList(), val pendientes: Int = 0) {
    /** RF-51: con alguna, la cabecera deja de decir «Solo lectura» y «Nueva consulta» crea una consulta (RF-10). */
    val escribeAlguna: Boolean get() = secciones.isNotEmpty()

    fun escribe(seccion: String): Boolean = seccion in secciones
}

/** El estado de la HC del paciente a partir de las [secciones] que escriben y sus [envios] (lo descartado no cuenta). */
fun estadoDeEscrituraHc(secciones: List<String>, envios: List<EnvioOdontologia>): EstadoDeEscrituraHc =
    EstadoDeEscrituraHc(secciones, pendientesDelPaciente(envios))

/** RF-30: el contador de la cabecera. */
fun textoDePendientes(pendientes: Int): String = when (pendientes) {
    0 -> "Todo enviado a la web"
    1 -> "1 cambio sin enviar"
    else -> "$pendientes cambios sin enviar"
}

/**
 * RF-3: la sección [seccion] (código del servidor) es de solo lectura si la HC se lee de la web ([soloLecturaDeLaWeb]) y no
 * escribe. Sin la web (sin URL), la 101: editable. Sin ninguna sección que escriba, la 102: todas en solo lectura.
 */
fun seccionEnSoloLectura(seccion: String, soloLecturaDeLaWeb: Boolean, secciones: List<String>): Boolean =
    soloLecturaDeLaWeb && seccion !in secciones

/**
 * La etiqueta de la tarjeta de una sección que no escribe mientras otra sí («Solo lectura»): la cabecera de la consulta ya no
 * lo dice (RF-51). Sin ninguna sección que escriba lo dice la cabecera, como en la 102; sin la web, nada.
 */
fun etiquetaDeSeccion(seccion: String, soloLecturaDeLaWeb: Boolean, secciones: List<String>): String? =
    "Solo lectura".takeIf { soloLecturaDeLaWeb && secciones.isNotEmpty() && seccion !in secciones }

/** RF-30: el estado de envío de la alerta o el odontograma (uno por paciente): el más importante de sus envíos vigentes. */
fun estadoDeLaAccion(envios: List<EnvioOdontologia>, accion: AccionOdontologia): EstadoEnvioOdontologia? =
    envios.firstOrNull { it.accion == accion && it.estado != EstadoEnvioOdontologia.Descartado }?.datoId?.let { estadoVisible(it, envios) }

// ---------- Montos de la pantalla (RF-24, RF-24b, RF-52) ----------
// Con la web ([conDecimales]) los montos del trabajo realizado tienen hasta 2 decimales y viajan en centavos, como las filas de
// la web; sin la web (la 101), enteros de hasta 8 dígitos, como siempre.

/** Lo que queda en «Debe» o «Haber» al escribir [nuevo]. */
fun aceptarMontoDeEntrada(nuevo: String, anterior: String, conDecimales: Boolean): String =
    if (conDecimales) aceptarMontoConDecimales(nuevo, anterior) else aceptarMonto(nuevo, anterior)

/** El valor de un monto aceptado: centavos con la web, unidades sin ella; vacío vale 0. */
fun valorDeEntrada(texto: String, conDecimales: Boolean): Long = if (conDecimales) centavosDeEntrada(texto) else valorDeMonto(texto)

/** «Saldo» mientras se escriben debe y haber. */
fun saldoDeEntrada(debe: String, haber: String, conDecimales: Boolean): Long = valorDeEntrada(debe, conDecimales) - valorDeEntrada(haber, conDecimales)

/** El texto con el que se abre el monto de una fila en la edición: con la web, dos decimales y signo («1500,50», «-250,50»). */
fun textoInicialDeMonto(valor: Long, conDecimales: Boolean): String = if (conDecimales) montoParaMostrar(valor) else "$valor"

/**
 * RF-24b: el monto que se guarda al editar: si el texto sigue como se abrió, el [original] exacto (aunque sea negativo o la
 * entrada no lo acepte); si no, lo escrito.
 */
fun valorDeEdicion(texto: String, original: Long, conDecimales: Boolean): Long =
    if (texto == textoInicialDeMonto(original, conDecimales)) original else valorDeEntrada(texto, conDecimales)

// ---------- Rechazos y conflictos (RF-16, RF-34, RF-40) ----------

/** Lo que el médico puede hacer con un envío que no salió: «Reintentar» o «Descartar» un rechazo; «Ver lo de la web» o «Enviar igual» un conflicto. */
enum class AccionDeEnvio(val texto: String) {
    REINTENTAR("Reintentar"),
    DESCARTAR("Descartar"),
    VER_LO_DE_LA_WEB("Ver lo de la web"),
    ENVIAR_IGUAL("Enviar igual"),
}

/** RF-34, RF-40: las acciones que ofrece el estado de un dato; ninguna mientras falta enviar, se envía o espera. */
fun accionesDeEnvio(estado: EstadoEnvioOdontologia?): List<AccionDeEnvio> = when (estado) {
    is EstadoEnvioOdontologia.Rechazado -> listOf(AccionDeEnvio.REINTENTAR, AccionDeEnvio.DESCARTAR)
    is EstadoEnvioOdontologia.Conflicto -> listOf(AccionDeEnvio.VER_LO_DE_LA_WEB, AccionDeEnvio.ENVIAR_IGUAL)
    else -> emptyList()
}

/**
 * Las claves de los envíos del dato [datoId] a los que va [accion]: los rechazados o los en conflicto, en su orden. RF-16:
 * «Reintentar» lo que esperaba una consulta que no se creó vuelve a intentar también su alta (rechazada o descartada), primero.
 */
fun clavesDeLaAccion(datoId: String, envios: List<EnvioOdontologia>, accion: AccionDeEnvio): List<String> {
    // Spec 108: una cuota generada va al envío de su «Generar cuotas».
    val delDato = envios.filter { it.cubre(datoId) }.sortedBy { it.orden }
    // Spec 104 (RF-77): lo que no salió porque la ficha no se creó va con la ficha y las consultas que esperaban de ella.
    val porFicha = delDato.filter { (it.estado as? EstadoEnvioOdontologia.Rechazado)?.motivo == MOTIVO_FICHA_NO_CREADA }
    if (porFicha.isNotEmpty() && (accion == AccionDeEnvio.REINTENTAR || accion == AccionDeEnvio.DESCARTAR)) {
        val consultas = porFicha.mapNotNull { it.consultaId }.toSet() + porFicha.filter { it.accion == AccionOdontologia.CONSULTA_ALTA }.map { it.datoId }
        val altas = envios.filter { it.accion == AccionOdontologia.CONSULTA_ALTA && it.datoId in consultas }
        val fichas = altas.mapNotNull { it.datos[DATO_FICHA] }.toSet()
        val cadena = when (accion) {
            // Reintentar: la ficha, el alta y lo del dato (lo demás espera su propio «Reintentar»).
            AccionDeEnvio.REINTENTAR -> envios.filter { it.clave in fichas } + altas + porFicha
            // Descartar la ficha descarta todo lo que esperaba de ella (si no, quedaría pendiente para siempre).
            else -> envios.filter { it.clave in fichas } + altas + envios.filter { it.consultaId in consultas }
        }
        return cadena.filter { it.estado != EstadoEnvioOdontologia.Descartado }.distinctBy { it.clave }.sortedBy { it.orden }.map { it.clave }
    }
    return when (accion) {
        AccionDeEnvio.DESCARTAR -> delDato.filter { it.estado is EstadoEnvioOdontologia.Rechazado }.map { it.clave }
        AccionDeEnvio.VER_LO_DE_LA_WEB, AccionDeEnvio.ENVIAR_IGUAL -> delDato.filter { it.estado is EstadoEnvioOdontologia.Conflicto }.map { it.clave }
        AccionDeEnvio.REINTENTAR -> {
            val rechazados = delDato.filter { it.estado is EstadoEnvioOdontologia.Rechazado }
            val consultas = rechazados.filter { (it.estado as EstadoEnvioOdontologia.Rechazado).motivo == MOTIVO_CONSULTA_NO_CREADA }.mapNotNull { it.consultaId }.toSet()
            val altas = envios.filter {
                it.accion == AccionOdontologia.CONSULTA_ALTA && it.datoId in consultas &&
                    (it.estado is EstadoEnvioOdontologia.Rechazado || it.estado == EstadoEnvioOdontologia.Descartado)
            }
            (altas + rechazados).map { it.clave }
        }
    }
}

/**
 * RF-34, RF-41: al descartar el alta de una fila creada en el dispositivo (plan, trabajo o radiografía `odp-`), la fila se oculta (queda
 * inactiva, sin borrarse ni enviarse): la web no la tiene. La consulta no: su alta se reintenta desde lo que cuelga de ella (RF-16).
 */
fun ocultaAlDescartar(envio: EnvioOdontologia): Boolean =
    (envio.accion.esAlta && envio.accion != AccionOdontologia.CONSULTA_ALTA && esPropioOdontologia(envio.datoId)) || yaNoExisteEnLaWeb(envio)

/** RF-41: la web respondió que la fila ya no existe; al descartar o al releer sin ella, deja de verse (sin borrarse ni enviarse). */
fun yaNoExisteEnLaWeb(envio: EnvioOdontologia): Boolean = (envio.estado as? EstadoEnvioOdontologia.Rechazado)?.yaNoExiste == true
