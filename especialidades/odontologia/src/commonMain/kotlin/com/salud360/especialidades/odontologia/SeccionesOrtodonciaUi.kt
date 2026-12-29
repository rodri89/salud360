package com.salud360.especialidades.odontologia

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.odontologia.AFECCIONES_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.AccionDeEnvio
import com.salud360.core.data.odontologia.CuotaParaMostrar
import com.salud360.core.data.odontologia.FormularioDeUnaFila
import com.salud360.core.data.odontologia.GRUPOS_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.GRUPOS_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.GrupoDeCasillas
import com.salud360.core.data.odontologia.OpcionDeCasilla
import com.salud360.core.data.odontologia.OrtodonciaDelPaciente
import com.salud360.core.data.odontologia.RespuestaTratamiento
import com.salud360.core.data.odontologia.SeccionDeUnaFila
import com.salud360.core.data.odontologia.TextosOdontologia as T
import com.salud360.core.data.odontologia.TextosOrtodoncia as TO
import com.salud360.especialidades.odontologia.TextosPlanDePagos as TP
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.data.repos.hoy
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.ui.components.CheckboxField
import com.salud360.core.ui.components.ConfirmDialog
import com.salud360.core.ui.components.DateField
import com.salud360.core.ui.components.SectionCard
import com.salud360.core.ui.components.SiNoField
import com.salud360.core.ui.components.StatusChip
import com.salud360.core.ui.components.TextAreaField
import com.salud360.core.ui.components.TextField
import com.salud360.core.ui.theme.Salud360Colors
import com.salud360.features.hc.SeccionContext
import com.salud360.features.hc.secciones.LocalGuardandoConsulta
import org.koin.compose.koinInject

// Las cuatro secciones de la consulta de ortodoncia de la web (spec 105, T8): Historia médica, Examen clínico, Examen intrabucal y
// Plan de pagos. Son datos del paciente (RF-31), no de la consulta. Spec 108 (A5): las tres de una fila se editan en una consulta
// (RF-1) y siguen en solo lectura en la vista sin consulta (RF-2), con «Solo lectura» en la tarjeta solo ahí; qué se ve y qué se
// guarda lo decide `EstadoSeccionDeUnaFila`. El plan de pagos (A6) se edita cuota por cuota con `EstadoPlanDePagos`, con las
// mismas reglas de consulta y vista sin consulta. Cerradas al empezar, como las demás de odontología.

@Composable
fun HistoriaMedicaSeccion(s: SeccionDef, ctx: SeccionContext) =
    SeccionDeUnaFilaTarjeta(s, rememberEntorno(ctx, codigoDeSeccion(SeccionDeUnaFila.HISTORIA_MEDICA)), SeccionDeUnaFila.HISTORIA_MEDICA)

@Composable
fun ExamenClinicoSeccion(s: SeccionDef, ctx: SeccionContext) =
    SeccionDeUnaFilaTarjeta(s, rememberEntorno(ctx, codigoDeSeccion(SeccionDeUnaFila.EXAMEN_CLINICO)), SeccionDeUnaFila.EXAMEN_CLINICO)

@Composable
fun ExamenIntrabucalSeccion(s: SeccionDef, ctx: SeccionContext) =
    SeccionDeUnaFilaTarjeta(s, rememberEntorno(ctx, codigoDeSeccion(SeccionDeUnaFila.EXAMEN_INTRABUCAL)), SeccionDeUnaFila.EXAMEN_INTRABUCAL)

@Composable
fun PlanPagosSeccion(s: SeccionDef, ctx: SeccionContext) = PlanPagosSeccion(s, rememberEntorno(ctx, OdontologiaRepository.SECCION_PLAN_PAGOS))

/**
 * La tarjeta de una sección de una fila con su [EntornoDeSeccion]: el de una consulta (editable si la sección escribe, con esa
 * consulta como referencia del cambio) o el de la vista sin consulta ([enLaVistaSinConsulta], siempre solo lectura). Arriba, la
 * marca «Ya no figura en la web», el estado del envío (104) y el aviso (borrador con «Descartar», o «Sin datos cargados en la
 * web», también sobre el formulario vacío de una sin cargar: RF-17); abajo, el formulario.
 */
@Composable
internal fun SeccionDeUnaFilaTarjeta(s: SeccionDef, ctx: EntornoDeSeccion, seccion: SeccionDeUnaFila, enLaVistaSinConsulta: Boolean = false) {
    val repo = koinInject<OdontologiaRepository>()
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura, seccion) {
        EstadoSeccionDeUnaFila(
            scope = ctx.scope,
            ahora = ::ahoraMillis,
            seccion = seccion,
            guardar = { f ->
                // Solo en el dispositivo y a la cola: el envío sale después, nunca desde el autoguardado.
                if (seccion == SeccionDeUnaFila.HISTORIA_MEDICA) repo.guardarHistoriaMedica(ctx.pacienteId, ctx.consultaId, f)
                else repo.guardarExamen(ctx.pacienteId, ctx.consultaId, seccion, f)
            },
            borrarBorrador = { repo.descartarBorradorHistoriaMedica(ctx.pacienteId) },
            alGuardar = ctx.alGuardar,
            alFallar = ctx.alFallar,
            soloLectura = ctx.soloLectura,
        )
    }
    val o = rememberOrtodoncia(ctx.pacienteId)
    LaunchedEffect(estado, o) { o?.let(estado::mostrar) }
    // El botón «Guardar» de la consulta: lo que el autoguardado tenía pendiente se guarda ya.
    val guardando = LocalGuardandoConsulta.current
    LaunchedEffect(estado, guardando) { if (guardando) estado.volcarYa() }
    val etiqueta = etiquetaDeOrtodoncia(enLaVistaSinConsulta, ctx.etiqueta)

    SectionCard(
        s.titulo,
        initiallyExpanded = false,
        trailing = etiqueta?.let { { StatusChip(it, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) } },
    ) {
        MarcaDeLaWeb(estado.marca)
        val envios = rememberEnvios(ctx.pacienteId)
        EnvioDelDato(EnvioDeDato(ctx, datoDeLaAccion(envios, accionDeSeccion(seccion)), envios) {})
        estado.aviso?.let { aviso ->
            Text(
                aviso,
                color = if (estado.puedeDescartarBorrador) Salud360Colors.Warning else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (estado.puedeDescartarBorrador) TextButton(onClick = estado::descartarBorrador) { Text(AccionDeEnvio.DESCARTAR.texto) }
        estado.formulario?.let { f ->
            when (seccion) {
                SeccionDeUnaFila.HISTORIA_MEDICA -> HistoriaMedica(f, estado)
                SeccionDeUnaFila.EXAMEN_CLINICO -> {
                    Text(TO.EXAMEN_EXTRABUCAL, style = MaterialTheme.typography.titleSmall)
                    Grupos(GRUPOS_EXAMEN_CLINICO, f, estado)
                }
                SeccionDeUnaFila.EXAMEN_INTRABUCAL -> Grupos(GRUPOS_EXAMEN_INTRABUCAL, f, estado)
            }
        }
    }
}

/** RF-32, RF-32b de la 105 y RF-10, RF-11: las ocho afecciones, SI / NO (sin elegir, borrador) y la medicación actual. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoriaMedica(f: FormularioDeUnaFila, estado: EstadoSeccionDeUnaFila) {
    Text(TO.HA_SUFRIDO, style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AFECCIONES_HISTORIA_MEDICA.forEach { Casilla(it, f, estado) }
    }
    SiNoField(
        TO.TRATAMIENTO_MEDICO,
        when (f.tratamiento) {
            RespuestaTratamiento.SI -> true
            RespuestaTratamiento.NO -> false
            RespuestaTratamiento.NINGUNA -> null
        },
        { estado.elegir(if (it) RespuestaTratamiento.SI else RespuestaTratamiento.NO) },
        enabled = estado.editable,
    )
    // Completa, con sus saltos de línea.
    TextAreaField(TO.MEDICACION_ACTUAL, f.medicacion, estado::escribirMedicacion, minLines = 2, readOnly = !estado.editable)
}

/** RF-33 de la 105 y RF-12: cada grupo con sus opciones, independientes como en la web, con los textos y el orden de la web. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Grupos(grupos: List<GrupoDeCasillas>, f: FormularioDeUnaFila, estado: EstadoSeccionDeUnaFila) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        grupos.forEach { g ->
            Text(listOfNotNull(g.titulo, g.subtitulo).joinToString(" — "), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { g.opciones.forEach { Casilla(it, f, estado) } }
        }
    }
}

@Composable
private fun Casilla(o: OpcionDeCasilla, f: FormularioDeUnaFila, estado: EstadoSeccionDeUnaFila) =
    CheckboxField(o.texto, o.campo in f.marcadas, { estado.marcar(o.campo, it) }, enabled = estado.editable)

// Anchos de las columnas del plan de pagos: si no entran, la tabla se desplaza a lo ancho (como el trabajo realizado).
private val COL_CUOTA = 120.dp
private val COL_VALOR = 110.dp
private val COL_DESCRIPCION = 200.dp
private val COL_EXTRA = 140.dp
private val COL_FECHA = 110.dp
private val COL_PAGADO = 80.dp
private val COL_ACCION = 112.dp

/**
 * RF-34, RF-35, RF-38 de la 105 y RF-20 a RF-29 de la 108: la tabla de cuotas por fecha (e id), el valor con dos decimales, la
 * marca de cada cuota que ya no figura y su estado de envío. En una consulta que escribe: «Agregar cuota» y «Generar cuotas»
 * (diálogos), «Pagado» desde la fila, lápiz (diálogo) y borrar con confirmación; en la vista sin consulta, solo lectura con
 * «Solo lectura» (RF-2).
 */
@Composable
internal fun PlanPagosSeccion(s: SeccionDef, ctx: EntornoDeSeccion, enLaVistaSinConsulta: Boolean = false) {
    val repo = koinInject<OdontologiaRepository>()
    val ambitoDePantalla = rememberCoroutineScope()
    val avisos = remember(ctx.pacienteId) { AvisosBreves(ambitoDePantalla) }
    val estado = remember(ctx.pacienteId, ctx.consultaId, ctx.soloLectura) {
        EstadoPlanDePagos(ctx.scope, DatosPlanDePagosDelRepositorio(repo, ctx.pacienteId, ctx.consultaId), ::hoy, avisos, ctx.soloLectura)
    }
    val o = rememberOrtodoncia(ctx.pacienteId)
    LaunchedEffect(estado, o) { o?.let(estado::mostrar) }
    val etiqueta = etiquetaDeOrtodoncia(enLaVistaSinConsulta, ctx.etiqueta)

    Column {
        SectionCard(
            s.titulo,
            initiallyExpanded = false,
            trailing = etiqueta?.let { { StatusChip(it, MaterialTheme.colorScheme.onSurfaceVariant, pequeno = true) } },
        ) {
            val cuotas = estado.cuotas
            if (cuotas == null) estado.aviso?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (estado.puedeAgregar) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = estado::abrirAlta) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(TP.AGREGAR_CUOTA)
                    }
                    OutlinedButton(onClick = estado::abrirGenerar) { Text(TP.GENERAR_CUOTAS) }
                }
            }
            if (cuotas != null) TablaDeCuotas(cuotas, estado, ctx)
        }
        AvisoBreveVista(avisos.actual)
    }

    estado.edicion?.let { DialogoCuota(it, estado, avisos) }
    estado.generar?.let { DialogoGenerar(it, estado, avisos) }
    estado.confirmacionDeBaja?.let { texto ->
        ConfirmDialog(
            title = TP.BORRAR_CUOTA,
            message = texto,
            onConfirm = estado::confirmarBaja,
            onDismiss = estado::cancelarBaja,
            confirmText = TP.BORRAR,
            destructive = true,
        )
    }
}

@Composable
private fun TablaDeCuotas(cuotas: List<CuotaParaMostrar>, estado: EstadoPlanDePagos, ctx: EntornoDeSeccion) {
    val editable = !estado.soloLectura
    val anchos = listOf(COL_CUOTA, COL_VALOR, COL_DESCRIPCION, COL_EXTRA, COL_FECHA, COL_PAGADO)
    val alineaciones = listOf(TextAlign.Start, TextAlign.End, TextAlign.Start, TextAlign.Start, TextAlign.Start, TextAlign.Center)
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TO.COLUMNAS_PLAN_DE_PAGOS.forEachIndexed { i, c -> Encabezado(c, anchos[i], alineaciones[i]) }
            if (editable) Encabezado(T.ACCION, COL_ACCION, TextAlign.Center)
        }
        HorizontalDivider(Modifier.width(anchos.fold(if (editable) COL_ACCION else 0.dp) { a, b -> a + b }))
        val envios = rememberEnvios(ctx.pacienteId)
        cuotas.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.cuota, modifier = Modifier.width(COL_CUOTA))
                Text(c.valor, textAlign = TextAlign.End, modifier = Modifier.width(COL_VALOR))
                Column(Modifier.width(COL_DESCRIPCION)) {
                    Text(c.descripcion)
                    MarcaDeLaWeb(YA_NO_FIGURA_EN_LA_WEB.takeIf { c.yaNoFigura })
                    // RF-29: el estado del envío de la cuota (también si salió en un «Generar cuotas»), con Reintentar/Descartar.
                    EnvioDelDato(EnvioDeDato(ctx, c.id, envios) {})
                }
                Text(c.extra, modifier = Modifier.width(COL_EXTRA))
                Text(c.fecha, modifier = Modifier.width(COL_FECHA))
                Row(Modifier.width(COL_PAGADO), horizontalArrangement = Arrangement.Center) {
                    Checkbox(
                        checked = c.pagado,
                        onCheckedChange = if (editable) ({ estado.marcarPagada(c.id, it) }) else null,
                        enabled = editable,
                    )
                }
                if (editable) Row(Modifier.width(COL_ACCION), horizontalArrangement = Arrangement.Center) {
                    if (estado.sePuedeEditar(c.id)) {
                        IconButton(onClick = { estado.abrirEdicion(c.id) }) { Icon(Icons.Default.Edit, contentDescription = TP.EDITAR_CUOTA) }
                    }
                    IconButton(onClick = { estado.pedirBaja(c.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = TP.BORRAR_CUOTA, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** RF-20, RF-21, RF-24: el alta («Cuota adicional» de hoy) o la edición de una cuota. Los avisos se ven también dentro del diálogo. */
@Composable
private fun DialogoCuota(edicion: EdicionCuota, estado: EstadoPlanDePagos, avisos: AvisosBreves) {
    val c = edicion.cuota
    AlertDialog(
        onDismissRequest = estado::cancelarEdicion,
        title = { Text(if (edicion.esAlta) TP.AGREGAR_CUOTA else TP.EDITAR_CUOTA) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(TO.COLUMNAS_PLAN_DE_PAGOS[0], c.cuota, estado::escribirCuota)
                TextField(TO.COLUMNAS_PLAN_DE_PAGOS[1], c.valor, estado::escribirValor, keyboardType = KeyboardType.Decimal)
                TextAreaField(TO.COLUMNAS_PLAN_DE_PAGOS[2], c.descripcion, estado::escribirDescripcion, minLines = 2)
                TextField(TO.COLUMNAS_PLAN_DE_PAGOS[3], c.extra, estado::escribirExtra)
                DateField(T.FECHA, c.fecha, estado::cambiarFecha)
                AvisoBreveVista(avisos.actual)
            }
        },
        confirmButton = { TextButton(onClick = estado::guardarEdicion, enabled = !estado.guardandoEdicion) { Text(T.GUARDAR) } },
        dismissButton = { TextButton(onClick = estado::cancelarEdicion) { Text(T.CANCELAR) } },
    )
}

/** RF-22, RF-22b: cantidad y valor de las cuotas iniciales y mensuales; solo agrega (RF-23). */
@Composable
private fun DialogoGenerar(g: GenerarCuotas, estado: EstadoPlanDePagos, avisos: AvisosBreves) {
    AlertDialog(
        onDismissRequest = estado::cancelarGenerar,
        title = { Text(TP.GENERAR_CUOTAS) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(TP.CUOTAS_INICIALES, g.iniciales, estado::escribirIniciales, Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    TextField(TP.VALOR_INICIALES, g.valorIniciales, estado::escribirValorIniciales, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(TP.CUOTAS_MENSUALES, g.mensuales, estado::escribirMensuales, Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    TextField(TP.VALOR_MENSUALES, g.valorMensuales, estado::escribirValorMensuales, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                }
                AvisoBreveVista(avisos.actual)
            }
        },
        confirmButton = { TextButton(onClick = estado::guardarGenerar, enabled = !estado.guardandoEdicion) { Text(TP.GENERAR) } },
        dismissButton = { TextButton(onClick = estado::cancelarGenerar) { Text(T.CANCELAR) } },
    )
}

/** Lo de ortodoncia del paciente (lo último traído de la ficha vinculada); `null` mientras se lee la base la primera vez. */
@Composable
private fun rememberOrtodoncia(pacienteId: String): OrtodonciaDelPaciente? {
    val repo = koinInject<OdontologiaRepository>()
    val o by remember(pacienteId) { repo.observarOrtodoncia(pacienteId) }.collectAsState(null)
    return o
}

@Composable
private fun Encabezado(texto: String, ancho: Dp, alineacion: TextAlign) {
    Text(
        texto,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = alineacion,
        modifier = Modifier.width(ancho),
    )
}
