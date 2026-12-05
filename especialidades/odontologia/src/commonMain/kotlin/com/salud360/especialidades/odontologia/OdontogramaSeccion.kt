package com.salud360.especialidades.odontologia

import com.salud360.features.hc.secciones.LocalGuardandoConsulta
import com.salud360.core.data.odontologia.AccionOdontologia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.odontologia.Cara
import com.salud360.core.data.odontologia.ColorCara
import com.salud360.core.data.odontologia.Cruz
import com.salud360.core.data.odontologia.DisposicionOdontograma
import com.salud360.core.data.odontologia.EstadoPieza
import com.salud360.core.data.odontologia.FilaOdontograma
import com.salud360.core.data.odontologia.ODONTOGRAMAS
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextAreaField
import com.salud360.core.ui.components.TextField
import com.salud360.features.hc.SeccionContext
import org.koin.compose.koinInject

/** RF-40: lado del diagrama y del casillero, al menos el de la web (40 px CSS). */
private val LADO_PIEZA = 44.dp

/** RF-34: cuánto hay que mantener presionado el centro para poner la cruz. */
private const val PULSACION_LARGA_MS = 800L

// Colores de la web (spec 101, «Definiciones»). El verde del tilde no tiene código en la spec.
private val BLANCO = Color(0xFFFFFFFF)
private val AZUL = Color(0xFF1976D2)
private val ROJO = Color(0xFFD32F2F)
private val NEGRO = Color(0xFF000000)
private val VERDE_TILDE = Color(0xFF2E7D32)
private val BORDE = Color(0xFF616161)

/**
 * «Odontograma» (spec 101, RF-30 a RF-41): «Tiempo estimado» y «Plan Tratamiento» arriba y los dos odontogramas (adultos y
 * niños) con desplazamiento horizontal si no entran. Cada pieza: casillero, número y diagrama (en espejo en la fila de abajo).
 * Tocar una cara cambia su color, mantener el centro 800 ms pone la cruz, tocar los trazos la avanza, tocar el número prende
 * el tilde. Se autoguarda (RF-8) en el `viewModelScope` de la consulta. Siempre editable (RF-6b) y cerrada al empezar (RF-5).
 * Sin leyenda (RF-41).
 */
@Composable
fun OdontogramaSeccion(s: SeccionDef, ctx: SeccionContext) = OdontogramaSeccion(s, rememberEntorno(ctx, "odontograma"))

/** La sección con su [EntornoDeSeccion]: el de una consulta o el de la vista sin consulta (spec 102, RF-54). */
@Composable
internal fun OdontogramaSeccion(s: SeccionDef, ctx: EntornoDeSeccion) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura) {
        EstadoOdontograma(
            scope = ctx.scope,
            ahora = ::ahoraMillis,
            guardar = { repo.guardarOdontograma(ctx.pacienteId, ctx.consultaId, it) },
            leer = { repo.odontograma(ctx.pacienteId) },
            alGuardar = ctx.alGuardar,
            alFallar = ctx.alFallar,
            avisos = avisos,
            soloLectura = ctx.soloLectura,
        )
    }
    // El botón «Guardar» de la consulta: lo que el autoguardado tenía pendiente se guarda ya.
    val guardando = LocalGuardandoConsulta.current
    LaunchedEffect(estado, guardando) { if (guardando) estado.volcarYa() }
    val ausencias = rememberAusencias(ctx, repo)
    val odontograma = estado.odontograma

    Column {
        SectionCard(s.titulo, initiallyExpanded = false, trailing = ctx.etiqueta?.let { e -> { StatusChip(e, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) } }) {
            // Corrección C2: cada vez que se despliega la tarjeta se vuelve a leer la base (lo de otra pestaña), sin pisar lo pendiente.
            LaunchedEffect(estado) { estado.recargar(); ausencias.recargar() }
            MarcaDeLaWeb(ausencias.marcaDeOdontograma)
            // Spec 104 (RF-30): el estado del envío del odontograma.
            val envios = rememberEnvios(ctx.pacienteId)
            EnvioDelDato(EnvioDeDato(ctx, datoDeLaAccion(envios, AccionOdontologia.ODONTOGRAMA), envios) { estado.recargar(); ausencias.recargar() })
            // Spec 102 (RF-50): con la lectura de la web los campos son de solo lectura y los gestos no hacen nada.
            TextField(
                T.TIEMPO_ESTIMADO, odontograma.tiempoEstimado, estado::escribirTiempoEstimado,
                placeholder = T.AYUDA_TIEMPO_ESTIMADO.takeIf { !estado.soloLectura }, readOnly = estado.soloLectura,
            )
            TextAreaField(
                T.PLAN_TRATAMIENTO_CAMPO, odontograma.planTratamiento, estado::escribirPlanTratamiento,
                minLines = 3, placeholder = T.AYUDA_PLAN_TRATAMIENTO.takeIf { !estado.soloLectura }, readOnly = estado.soloLectura,
            )
            Column(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                ODONTOGRAMAS.forEach { Grilla(it, estado) }
            }
        }
        AvisoBreveVista(avisos.actual)
    }
}

@Composable
private fun Grilla(disposicion: DisposicionOdontograma, estado: EstadoOdontograma) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Fila(disposicion.arriba, arriba = true, estado)
        Fila(disposicion.abajo, arriba = false, estado)
    }
}

/** RF-31: las dos mitades con un espacio entre ellas. */
@Composable
private fun Fila(fila: FilaOdontograma, arriba: Boolean, estado: EstadoOdontograma) {
    Row(verticalAlignment = Alignment.Top) {
        Mitad(fila.izquierda, arriba, estado)
        Spacer(Modifier.width(24.dp))
        Mitad(fila.derecha, arriba, estado)
    }
}

@Composable
private fun Mitad(piezas: List<Int>, arriba: Boolean, estado: EstadoOdontograma) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        piezas.forEach { Pieza(it, estado.odontograma.pieza(it), arriba, estado) }
    }
}

/** RF-32: arriba casillero, número y diagrama; abajo, en espejo. */
@Composable
private fun Pieza(numero: Int, pieza: EstadoPieza, arriba: Boolean, estado: EstadoOdontograma) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val casillero: @Composable () -> Unit = { Casillero(numero, pieza, estado) }
        val numeroDePieza: @Composable () -> Unit = {
            Text(
                "$numero",
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(LADO_PIEZA).clickable { estado.tocarNumero(numero) }.padding(vertical = 2.dp),
            )
        }
        val diagrama: @Composable () -> Unit = {
            Diagrama(
                numero, pieza,
                alTocar = { estado.tocar(numero, it) },
                alMantener = { estado.pulsacionLarga(numero, it) },
            )
        }
        if (arriba) {
            casillero(); numeroDePieza(); diagrama()
        } else {
            diagrama(); numeroDePieza(); casillero()
        }
    }
}

/** RF-36 y RF-37: hasta 2 caracteres tal cual y el tilde verde. */
@Composable
private fun Casillero(numero: Int, pieza: EstadoPieza, estado: EstadoOdontograma) {
    Box(Modifier.size(LADO_PIEZA).border(1.dp, BORDE), contentAlignment = Alignment.Center) {
        BasicTextField(
            value = pieza.casillero,
            onValueChange = { estado.escribirCasillero(numero, it) },
            readOnly = estado.soloLectura,
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Casillero de la pieza $numero" },
        )
        if (pieza.tilde) {
            Text("✓", color = VERDE_TILDE, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp))
        }
    }
}

/**
 * El diagrama dibujado con la geometría de [zonaTocada]. Un toque (soltar antes de [PULSACION_LARGA_MS]) va a [alTocar]; mantener
 * hasta ese tiempo va a [alMantener]. Si el gesto lo toma el desplazamiento horizontal, no hace nada.
 */
@Composable
private fun Diagrama(numero: Int, pieza: EstadoPieza, alTocar: (ZonaDiagrama?) -> Unit, alMantener: (ZonaDiagrama?) -> Unit) {
    val actual by rememberUpdatedState(pieza)
    val tocar by rememberUpdatedState(alTocar)
    val mantener by rememberUpdatedState(alMantener)
    Canvas(
        Modifier.size(LADO_PIEZA)
            .semantics { contentDescription = "Pieza $numero" }
            .pointerInput(numero) {
                awaitEachGesture {
                    val abajo = awaitFirstDown()
                    var cancelado = false
                    val arriba = withTimeoutOrNull(PULSACION_LARGA_MS) {
                        waitForUpOrCancellation().also { if (it == null) cancelado = true }
                    }
                    val zona = zonaTocada(abajo.position.x / size.width, abajo.position.y / size.height, actual.cruz != Cruz.SIN)
                    when {
                        cancelado -> Unit
                        arriba != null -> {
                            arriba.consume()
                            tocar(zona)
                        }
                        else -> {
                            mantener(zona)
                            waitForUpOrCancellation()?.consume()
                        }
                    }
                }
            },
    ) {
        val w = size.width
        val h = size.height
        fun p(x: Float, y: Float) = Offset(x * w, y * h)
        val centro = p(0.5f, 0.5f)
        val triangulos = mapOf(
            Cara.SUPERIOR to listOf(p(0f, 0f), p(1f, 0f)),
            Cara.DERECHA to listOf(p(1f, 0f), p(1f, 1f)),
            Cara.INFERIOR to listOf(p(1f, 1f), p(0f, 1f)),
            Cara.IZQUIERDA to listOf(p(0f, 1f), p(0f, 0f)),
        )
        triangulos.forEach { (cara, lado) ->
            val path = Path().apply {
                moveTo(lado[0].x, lado[0].y)
                lineTo(lado[1].x, lado[1].y)
                lineTo(centro.x, centro.y)
                close()
            }
            drawPath(path, colorDe(pieza.color(cara)))
            drawPath(path, BORDE, style = Stroke(width = 1.dp.toPx()))
        }
        drawCircle(colorDe(pieza.color(Cara.CENTRO)), radius = RADIO_CENTRO * w, center = centro)
        drawCircle(BORDE, radius = RADIO_CENTRO * w, center = centro, style = Stroke(width = 1.dp.toPx()))
        if (pieza.cruz != Cruz.SIN) {
            val color = if (pieza.cruz == Cruz.ROJA) ROJO else NEGRO
            drawLine(color, p(INICIO_CRUZ, INICIO_CRUZ), p(FIN_CRUZ, FIN_CRUZ), strokeWidth = GROSOR_CRUZ * w, cap = StrokeCap.Butt)
            drawLine(color, p(FIN_CRUZ, INICIO_CRUZ), p(INICIO_CRUZ, FIN_CRUZ), strokeWidth = GROSOR_CRUZ * w, cap = StrokeCap.Butt)
        }
    }
}

private fun colorDe(color: ColorCara): Color = when (color) {
    ColorCara.BLANCO -> BLANCO
    ColorCara.AZUL -> AZUL
    ColorCara.ROJO -> ROJO
}
