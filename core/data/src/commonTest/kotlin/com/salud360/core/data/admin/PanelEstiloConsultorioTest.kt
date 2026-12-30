package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.DatosNormalizados
import com.salud360.core.data.consultorio.LEYENDA_CAMBIO_DE_NOMBRE_O_DIRECCION
import com.salud360.core.data.consultorio.LEYENDA_SIN_TELEFONO
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TEXTO_COLOR_INVALIDO
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.repos.AccionDeEstilo
import com.salud360.core.data.repos.AvisoDeEstilo
import com.salud360.core.data.repos.ImagenDelAlta
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010 (T9; RF-2, RF-3, RF-5, RF-6, RF-8, RF-10 a RF-21, RF-47): la lógica del editor de estilo e ícono de la pestaña
 * «Consultorios», sin Compose. Turnos falso con `CompletableDeferred`; tiempo virtual; datos inventados.
 */
class PanelEstiloConsultorioTest {
    private val id5 = TobbIds.consultorio(5)
    private val id6 = TobbIds.consultorio(6)

    private val conEstilo = Consultorio(
        id5, "Dique Inventado 433", colorPrimario = "#111111", colorSecundario = "#eeeeee", colorTerciario = "#333333",
        colorTitulo = "#ffffff", colorSubtitulo = "#dddddd", tipoLetra = "Georgia, serif", estiloEstado = Consultorio.ESTILO_PROPIO,
        iconoVersion = "c5_1.png", iconoEstado = Consultorio.ICONO_GUARDADO, iconoRuta = "/tmp/c5.png",
    )
    private val sinEstilo = Consultorio(id6, "Rincón Inventado 615", estiloEstado = Consultorio.ESTILO_SIN_ESTILO_PROPIO, iconoEstado = Consultorio.ICONO_SIN_ICONO)

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 0, 100, 8, 6, 0, 0, 0) + ByteArray(16)
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)

    private class Turnos {
        val filas = MutableStateFlow<List<Consultorio>>(emptyList())
        val conexion = MutableStateFlow(true)
        val avisos = MutableSharedFlow<AvisoDeEstilo>(extraBufferCapacity = 16)
        val estilos = mutableListOf<Pair<Id, ValoresDelEstilo?>>()
        val subidas = mutableListOf<Pair<Id, String>>()
        val quitados = mutableListOf<Id>()
        val datos = mutableListOf<Pair<Id, DatosNormalizados>>()
        /** `EdicionDeConsultorios.enCurso`: datos guardándose o los pasos 2 y 3 de un alta (T17). */
        val externo = MutableStateFlow<Set<Id>>(emptySet())
        var respuesta = CompletableDeferred<AvisoDeEstilo>()
        val mostrados = mutableListOf<Pair<String, Boolean>>()
        /** El panel está en pantalla (T11): sus avisos los muestra él. */
        val cambios = CambiosSinGuardar().apply { panelEnPantalla.value = true }

        /** Lo que haría `EstiloDeConsultorios`: completa el pedido y publica el aviso. */
        suspend fun responder(aviso: AvisoDeEstilo) {
            respuesta.complete(aviso)
            avisos.emit(aviso)
        }
    }

    private fun TestScope.panel(t: Turnos) = PanelEstiloConsultorio(
        scope = backgroundScope,
        filas = t.filas,
        conexion = t.conexion,
        avisos = t.avisos,
        guardarEstilo = { id, v -> t.estilos += id to v; t.respuesta },
        subirIcono = { id, nombre, _ -> t.subidas += id to nombre; t.respuesta },
        quitarIcono = { id -> t.quitados += id; t.respuesta },
        guardarDatos = { id, d -> t.datos += id to d; t.respuesta },
        enCursoExterno = t.externo,
        avisar = { texto, error -> t.mostrados += texto to error },
        cambiosSinGuardar = t.cambios,
    )

    private fun TestScope.abierto(vararg filas: Consultorio, id: Id = id5): Pair<Turnos, PanelEstiloConsultorio> {
        val t = Turnos().apply { this.filas.value = filas.toList() }
        val p = panel(t)
        runCurrent()
        p.abrir(id)
        runCurrent()
        return t to p
    }

    // ---------- Ver (RF-1 a RF-3, RF-4) ----------

    @Test
    fun abre_con_el_estilo_guardado() = runTest {
        val (_, p) = abierto(conEstilo)
        val e = p.estado.value!!
        assertEquals(ValoresDelEstilo("#111111", "#eeeeee", "#333333", "#ffffff", "#dddddd", TipoDeLetra.GEORGIA), e.valores)
        assertNull(e.leyenda)
        assertNull(e.avisoDeTurnos)
        assertEquals(EstadoDelIcono.Guardado("/tmp/c5.png"), e.icono)
        assertTrue(e.puedeEditar)
        assertFalse(e.hayCambiosSinGuardar)
    }

    @Test
    fun sin_estilo_propio_y_a_medias() = runTest {
        val (t, p) = abierto(sinEstilo, id = id6)
        // Cambiado a propósito (spec 010, cambio del 2026-12-28, RF-61c): arranca con los colores de la app y la leyenda nueva.
        assertEquals(COLORES_INICIALES_DE_LA_APP, p.estado.value!!.valores)
        assertEquals("Sin estilo propio: la web de turnos usa los colores del sitio y la app, los suyos. Estos son los colores de la app como punto de partida.", p.estado.value!!.leyenda)
        assertFalse(p.estado.value!!.hayCambiosSinGuardar, "RF-61c: abrirlo no cuenta como cambio")
        assertEquals(EstadoDelIcono.SinIcono, p.estado.value!!.icono)

        t.filas.value = listOf(sinEstilo.copy(estiloEstado = Consultorio.ESTILO_PROPIO, colorPrimario = "#123456"))
        runCurrent()
        assertEquals("#123456", p.estado.value!!.valores.primario, "sin cambios propios, el editor sigue a lo guardado (RF-47)")
        assertEquals("Turnos no tiene un valor válido para: color secundario, color terciario, color del título, color del subtítulo, tipo de letra", p.estado.value!!.avisoDeTurnos)
        assertTrue(p.estado.value!!.puedeGuardar, "RF-3: se puede guardar para completarlo")
    }

    @Test
    fun estados_del_icono() {
        val c = conEstilo
        assertEquals(EstadoDelIcono.SinIcono, estadoDelIcono(c.copy(iconoVersion = null, iconoEstado = Consultorio.ICONO_SIN_ICONO, iconoRuta = null)))
        assertEquals(EstadoDelIcono.Guardado("/tmp/c5.png"), estadoDelIcono(c))
        assertEquals(EstadoDelIcono.Cargando("/tmp/c5.png"), estadoDelIcono(c.copy(iconoEstado = Consultorio.ICONO_DESCONOCIDO)))
        assertEquals(EstadoDelIcono.Cargando(null), estadoDelIcono(c.copy(iconoEstado = Consultorio.ICONO_DESCONOCIDO, iconoRuta = null)))
        assertEquals(EstadoDelIcono.NoSeCargo("/tmp/c5.png"), estadoDelIcono(c.copy(iconoEstado = Consultorio.ICONO_NO_DESCARGADO)))
        assertEquals(EstadoDelIcono.NoDibujable, estadoDelIcono(c.copy(iconoEstado = Consultorio.ICONO_NO_DIBUJABLE, iconoRuta = null)))
        assertEquals(EstadoDelIcono.SinIcono, estadoDelIcono(c.copy(iconoVersion = "consultorio_sin_foto.png", iconoEstado = Consultorio.ICONO_DESCONOCIDO)))
        assertEquals("No se pudo cargar el ícono", EstadoDelIcono.NoSeCargo(null).texto)
        assertEquals("copia guardada", TEXTO_COPIA_GUARDADA)
        assertEquals("El ícono está en un formato que la app no muestra; subí uno PNG o JPEG", EstadoDelIcono.NoDibujable.texto)
        assertEquals("Cargando ícono…", EstadoDelIcono.Cargando(null).texto)
        assertEquals("Sin ícono", EstadoDelIcono.SinIcono.texto)
    }

    // ---------- Solo lectura (RF-5, RF-6) ----------

    @Test
    fun inactivo_no_edita() = runTest {
        val (t, p) = abierto(conEstilo.copy(activo = false))
        val e = p.estado.value!!
        // Cambiado a propósito (spec 010, cambio del 2026-12-28, RF-61): el texto suma los datos.
        assertEquals("Inactivo: activalo para cambiar sus datos, el estilo o el ícono", e.leyendaInactivo)
        assertEquals(listOf(false, false, false, false, false), listOf(e.puedeEditar, e.puedeGuardar, e.puedeVolverAlDefecto, e.puedeSubir, e.puedeQuitar))
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#000000")
        p.elegirImagen("a.png", png, sePudoAbrir = true)
        p.guardar(); p.pedirVolverAlDefecto(); p.pedirQuitarIcono(); p.subirIcono()
        runCurrent()
        assertEquals("#111111", p.estado.value!!.valores.primario)
        assertNull(p.estado.value!!.imagen)
        assertNull(p.pregunta.value)
        assertTrue(t.estilos.isEmpty() && t.subidas.isEmpty() && t.quitados.isEmpty())
    }

    @Test
    fun sin_conexion_muestra_lo_guardado_y_no_edita() = runTest {
        val (t, p) = abierto(conEstilo)
        t.conexion.value = false
        runCurrent()
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#000000")
        p.elegirImagen("a.png", png, sePudoAbrir = true)
        runCurrent()
        val e = p.estado.value!!
        assertEquals("Sin conexión: se muestra lo último leído de turnos", e.avisoSinConexion)
        assertEquals(listOf(false, false, false, false), listOf(e.puedeGuardar, e.puedeVolverAlDefecto, e.puedeSubir, e.puedeQuitar))
        p.guardar(); p.pedirVolverAlDefecto(); p.pedirQuitarIcono(); p.subirIcono()
        runCurrent()
        assertNull(p.pregunta.value)
        assertTrue(t.estilos.isEmpty() && t.subidas.isEmpty() && t.quitados.isEmpty())

        t.conexion.value = true
        runCurrent()
        assertNull(p.estado.value!!.avisoSinConexion)
        assertTrue(p.estado.value!!.puedeGuardar)
    }

    // ---------- Cambiar el estilo (RF-7, RF-8, RF-10, RF-11, RF-13, RF-14) ----------

    @Test
    fun un_color_invalido_se_marca_y_no_deja_guardar() = runTest {
        val (t, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_TERCIARIO, "#fff")
        runCurrent()
        assertEquals(mapOf(CampoDelEstilo.COLOR_TERCIARIO to TEXTO_COLOR_INVALIDO), p.estado.value!!.erroresDeColor)
        assertFalse(p.estado.value!!.puedeGuardar)
        p.guardar()
        runCurrent()
        assertTrue(t.estilos.isEmpty())
    }

    @Test
    fun el_contraste_avisa_y_deja_guardar() = runTest {
        val (_, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_TITULO, "#111111")
        runCurrent()
        assertEquals(
            listOf(
                "El color del título se lee poco sobre el color primario",
                // Ya venía de turnos: subtítulo #dddddd sobre el secundario #eeeeee.
                "El color del subtítulo se lee poco sobre el color secundario",
            ),
            p.estado.value!!.avisosDeContraste,
        )
        assertTrue(p.estado.value!!.puedeGuardar)
    }

    @Test
    fun guardar_manda_los_valores_y_no_acepta_otro_cambio_mientras_tanto() = runTest {
        val (t, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "1A1A1A")
        p.cambiarTipoDeLetra(TipoDeLetra.VERDANA)
        runCurrent()
        assertTrue(p.estado.value!!.hayCambiosSinGuardar)

        p.guardar()
        runCurrent()
        assertEquals(listOf<Pair<Id, ValoresDelEstilo?>>(id5 to ValoresDelEstilo("1A1A1A", "#eeeeee", "#333333", "#ffffff", "#dddddd", TipoDeLetra.VERDANA)), t.estilos)
        assertTrue(p.estado.value!!.guardando)
        assertEquals("Guardando…", TEXTO_GUARDANDO)
        assertEquals(setOf(id5), p.enCurso.value)
        assertFalse(p.estado.value!!.puedeGuardar)
        p.guardar(); p.pedirVolverAlDefecto(); p.pedirQuitarIcono()
        runCurrent()
        assertEquals(1, t.estilos.size, "RF-14: un consultorio con un guardado en curso no acepta otro")
        assertNull(p.pregunta.value)

        t.filas.value = listOf(conEstilo.copy(colorPrimario = "#1a1a1a", tipoLetra = "Verdana, sans-serif"))
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_ESTILO, true, "Estilo de «Dique Inventado 433» guardado en turnos."))
        runCurrent()
        assertEquals(emptySet(), p.enCurso.value)
        assertEquals("Estilo de «Dique Inventado 433» guardado en turnos." to false, t.mostrados.single())
        assertFalse(p.estado.value!!.hayCambiosSinGuardar, "muestra lo que devolvió turnos")
        assertEquals("#1a1a1a", p.estado.value!!.valores.primario)
    }

    @Test
    fun un_rechazo_conserva_lo_elegido() = runTest {
        val (t, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#222222")
        p.guardar()
        runCurrent()
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_ESTILO, false, "Sin conexión con turnos: no se cambió nada"))
        runCurrent()
        assertEquals("Sin conexión con turnos: no se cambió nada" to true, t.mostrados.single())
        assertEquals("#222222", p.estado.value!!.valores.primario, "RF-12: conserva en pantalla lo elegido")
        assertTrue(p.estado.value!!.hayCambiosSinGuardar)
        assertTrue(p.estado.value!!.puedeGuardar)
    }

    @Test
    fun volver_al_estilo_por_defecto_pregunta_antes() = runTest {
        val (t, p) = abierto(conEstilo)
        p.pedirVolverAlDefecto()
        assertEquals(
            PreguntaDelEstilo(
                "¿Volver «Dique Inventado 433» al estilo por defecto? Se borran sus colores y su tipo de letra en turnos; el ícono no cambia.",
                "Volver al estilo por defecto", "Cancelar",
            ),
            p.pregunta.value,
        )
        p.cancelar()
        runCurrent()
        assertTrue(t.estilos.isEmpty())
        p.pedirVolverAlDefecto()
        p.confirmar()
        runCurrent()
        assertEquals(listOf<Pair<Id, ValoresDelEstilo?>>(id5 to null), t.estilos)
        assertNull(p.pregunta.value)
    }

    // ---------- Cambios sin guardar (RF-15) ----------

    @Test
    fun cambiar_de_consultorio_con_cambios_pregunta() = runTest {
        val (_, p) = abierto(conEstilo, sinEstilo)
        p.abrir(id6)
        runCurrent()
        assertEquals(id6, p.estado.value!!.consultorio.id, "sin cambios, cambia directo")

        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#000000")
        p.abrir(id5)
        runCurrent()
        assertEquals(PreguntaDelEstilo("Hay cambios sin guardar en «Rincón Inventado 615». ¿Descartarlos?", "Descartar", "Seguir editando"), p.pregunta.value)
        p.cancelar()
        runCurrent()
        assertEquals(id6, p.estado.value!!.consultorio.id, "«Seguir editando» se queda")
        assertEquals("#000000", p.estado.value!!.valores.primario)

        p.abrir(id5)
        p.confirmar()
        runCurrent()
        assertEquals(id5, p.estado.value!!.consultorio.id)
        p.abrir(id6)
        runCurrent()
        assertEquals(COLORES_INICIALES_DE_LA_APP, p.estado.value!!.valores, "lo descartado no vuelve")
    }

    @Test
    fun actualizar_o_salir_con_cambios_pregunta_y_sin_cambios_sigue() = runTest {
        val (t, p) = abierto(conEstilo)
        var actualizado = 0
        p.antesDe { actualizado++ }
        assertEquals(1, actualizado, "sin cambios no pregunta")

        p.elegirImagen("logo.png", png, sePudoAbrir = true)
        runCurrent()
        assertTrue(p.estado.value!!.hayCambiosSinGuardar, "una imagen elegida sin subir cuenta")
        var salio = false
        t.cambios.antesDeSalir { salio = true }
        assertEquals("Hay cambios sin guardar en «Dique Inventado 433». ¿Descartarlos?", p.pregunta.value?.texto)
        assertFalse(salio)
        p.confirmar()
        runCurrent()
        assertTrue(salio)
        assertNull(p.estado.value!!.imagen, "se descartó")

        p.cerrar()
        var otro = false
        t.cambios.antesDeSalir { otro = true }
        assertTrue(otro, "con el editor cerrado no hay nada que preguntar")
    }

    // ---------- Ícono (RF-16 a RF-21) ----------

    @Test
    fun una_imagen_invalida_no_habilita_subir() = runTest {
        val (t, p) = abierto(conEstilo)
        p.elegirImagen("a.gif", gif, sePudoAbrir = true)
        runCurrent()
        val e = p.estado.value!!
        assertEquals(MotivoDeIcono.TIPO.texto, e.imagen!!.aviso)
        assertFalse(e.puedeSubir)
        assertFalse(e.hayCambiosSinGuardar, "una imagen que no se puede subir no cuenta como cambio")
        p.subirIcono()
        runCurrent()
        assertTrue(t.subidas.isEmpty())
    }

    @Test
    fun una_imagen_con_la_cabecera_sana_que_no_se_puede_abrir_queda_rechazada() = runTest {
        val (t, p) = abierto(conEstilo)
        // La cabecera PNG está bien (300 × 100), pero la plataforma no pudo decodificarla: contenido roto.
        p.elegirImagen("rota.png", png, sePudoAbrir = false)
        runCurrent()
        val e = p.estado.value!!
        assertEquals(MotivoDeIcono.DANADA, (e.imagen!!.validado as com.salud360.core.data.consultorio.IconoValidado.Invalido).motivo)
        assertEquals("La imagen está dañada o no se puede abrir.", e.imagen!!.aviso)
        assertFalse(e.imagen!!.valida)
        assertFalse(e.puedeSubir, "no habilita «Subir ícono»")
        assertFalse(e.hayCambiosSinGuardar, "no cuenta como cambio")
        p.subirIcono()
        runCurrent()
        assertTrue(t.subidas.isEmpty(), "no se manda")
    }

    @Test
    fun los_otros_motivos_ganan_a_no_se_pudo_abrir() = runTest {
        val (_, p) = abierto(conEstilo)
        p.elegirImagen("a.gif", gif, sePudoAbrir = false)
        runCurrent()
        assertEquals(MotivoDeIcono.TIPO.texto, p.estado.value!!.imagen!!.aviso, "el orden de turnos: tipo antes que dañada")
    }

    @Test
    fun una_imagen_valida_se_previsualiza_y_se_sube_con_subir_icono() = runTest {
        val (t, p) = abierto(conEstilo)
        p.elegirImagen("logo.png", png, sePudoAbrir = true)
        runCurrent()
        assertEquals("Turnos la guarda en 300 × 300: si no es cuadrada, se verá deformada", p.estado.value!!.imagen!!.aviso)
        assertTrue(p.estado.value!!.puedeSubir)
        assertTrue(t.subidas.isEmpty(), "RF-16: recién con «Subir ícono»")

        p.subirIcono()
        runCurrent()
        assertEquals(listOf(id5 to "logo.png"), t.subidas)
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.SUBIR_ICONO, false, MotivoDeIcono.GRANDE.texto, MotivoDeIcono.GRANDE))
        runCurrent()
        assertTrue(p.estado.value!!.imagen != null, "RF-19: conserva la imagen para reintentar")

        t.respuesta = CompletableDeferred()
        p.subirIcono()
        runCurrent()
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.SUBIR_ICONO, true, "Ícono de «Dique Inventado 433» guardado en turnos."))
        runCurrent()
        assertNull(p.estado.value!!.imagen)
    }

    @Test
    fun quitar_el_icono_pregunta_antes_y_sin_icono_no_se_ofrece() = runTest {
        val (t, p) = abierto(conEstilo, sinEstilo)
        p.pedirQuitarIcono()
        assertEquals(
            PreguntaDelEstilo("¿Quitar el ícono de «Dique Inventado 433»? Va a quedar sin ícono en la web de turnos y en la app.", "Quitar ícono", "Cancelar"),
            p.pregunta.value,
        )
        p.confirmar()
        runCurrent()
        assertEquals(listOf(id5), t.quitados)

        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.QUITAR_ICONO, true, "Ícono de «Dique Inventado 433» quitado en turnos."))
        runCurrent()
        p.abrir(id6)
        runCurrent()
        assertFalse(p.estado.value!!.puedeQuitar)
    }

    // ---------- RF-15b ----------

    @Test
    fun el_aviso_llega_aunque_el_editor_ya_no_este_abierto() = runTest {
        val (t, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#222222")
        p.guardar()
        runCurrent()
        p.cerrar()
        runCurrent()
        assertNull(p.estado.value)

        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_ESTILO, true, "Estilo de «Dique Inventado 433» guardado en turnos."))
        runCurrent()
        assertEquals("Estilo de «Dique Inventado 433» guardado en turnos." to false, t.mostrados.single())
        assertEquals(emptySet(), p.enCurso.value)
    }

    @Test
    fun salir_con_un_guardado_en_curso_no_pregunta() = runTest {
        val (t, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#222222")
        p.guardar()
        runCurrent()
        var salio = false
        t.cambios.antesDeSalir { salio = true }
        assertTrue(salio, "RF-15b: lo que se está guardando no es un cambio sin guardar")
        assertNull(p.pregunta.value)
    }

    // ---------- T11: el aviso se muestra una sola vez, en el panel o en la App ----------

    @Test
    fun con_el_panel_fuera_de_pantalla_el_aviso_lo_muestra_la_app() = runTest {
        val (t, p) = abierto(conEstilo)
        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#222222")
        p.guardar()
        runCurrent()
        // El administrador se fue de «Administración» con el guardado en curso.
        t.cambios.panelEnPantalla.value = false
        val aviso = AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_ESTILO, true, "Estilo de «Dique Inventado 433» guardado en turnos.")
        assertTrue(t.cambios.avisoParaLaApp(aviso), "la App lo muestra")
        t.responder(aviso)
        runCurrent()
        assertTrue(t.mostrados.isEmpty(), "el panel no lo muestra: no sale dos veces")
        assertEquals(emptySet(), p.enCurso.value)

        t.cambios.panelEnPantalla.value = true
        assertFalse(t.cambios.avisoParaLaApp(aviso), "con el panel en pantalla, lo muestra el panel")
    }

    @Test
    fun sin_panel_en_pantalla_por_omision() {
        val cambios = CambiosSinGuardar()
        assertFalse(cambios.panelEnPantalla.value)
        assertTrue(cambios.avisoParaLaApp(AvisoDeEstilo(id5, AccionDeEstilo.QUITAR_ICONO, false, "x")))
    }

    // ---------- T18: el editor del consultorio completo (RF-56 a RF-61e, RF-65) ----------

    private val conDatos = conEstilo.copy(direccion = "Calle Inventada 1", telefono = "2914550000")

    @Test
    fun el_titulo_dice_editar_o_ver_y_un_inactivo_queda_todo_en_solo_lectura() = runTest {
        val (t, p) = abierto(conDatos)
        assertEquals("Editar «Dique Inventado 433»", p.estado.value!!.titulo)
        assertFalse(p.estado.value!!.soloLectura)
        assertEquals(listOf("Dique Inventado 433", "Calle Inventada 1", "2914550000"), p.estado.value!!.let { listOf(it.nombre, it.direccion, it.telefono) })
        assertTrue(p.estado.value!!.puedeEditarDatos)

        // RF-56c: con la respuesta de turnos a «Desactivar», el editor pasa a «Ver».
        t.filas.value = listOf(conDatos.copy(activo = false))
        runCurrent()
        val e = p.estado.value!!
        assertEquals("Ver «Dique Inventado 433»", e.titulo)
        assertTrue(e.soloLectura)
        assertEquals(listOf(false, false, false, false, false, false, false), listOf(e.puedeEditarDatos, e.puedeGuardarDatos, e.puedeEditar, e.puedeGuardar, e.puedeVolverAlDefecto, e.puedeSubir, e.puedeQuitar))
        p.cambiarDatos(CampoDeDatos.NOMBRE, "Otro Inventado")
        p.restablecerColores()
        p.guardarDatos()
        runCurrent()
        assertEquals("Dique Inventado 433", p.estado.value!!.nombre)
        assertEquals("#111111", p.estado.value!!.valores.primario)
        assertFalse(p.estado.value!!.hayCambiosSinGuardar)
        assertTrue(t.datos.isEmpty())
        assertTrue(e.leyendasDeDatos.isEmpty(), "en solo lectura no hay leyendas de edición")

        t.filas.value = listOf(conDatos)
        runCurrent()
        assertEquals("Editar «Dique Inventado 433»", p.estado.value!!.titulo, "al activarlo vuelve a «Editar»")
    }

    @Test
    fun sin_conexion_los_datos_quedan_en_solo_lectura() = runTest {
        val (t, p) = abierto(conDatos)
        t.conexion.value = false
        runCurrent()
        p.cambiarDatos(CampoDeDatos.DIRECCION, "Calle Inventada 2")
        p.guardarDatos()
        runCurrent()
        assertFalse(p.estado.value!!.puedeEditarDatos)
        assertFalse(p.estado.value!!.puedeGuardarDatos)
        assertEquals("Calle Inventada 1", p.estado.value!!.direccion)
        assertTrue(t.datos.isEmpty())
    }

    @Test
    fun guardar_datos_queda_deshabilitado_sin_cambios_y_con_solo_espacios_de_mas() = runTest {
        val (_, p) = abierto(conDatos)
        assertFalse(p.estado.value!!.puedeGuardarDatos, "RF-57b: sin cambios")
        p.cambiarDatos(CampoDeDatos.NOMBRE, "  Dique   Inventado 433 ")
        p.cambiarDatos(CampoDeDatos.TELEFONO, "0291 455-0000")
        runCurrent()
        assertFalse(p.estado.value!!.puedeGuardarDatos, "recortar espacios o quitar separadores no es un cambio")
        assertFalse(p.estado.value!!.hayCambiosSinGuardar)
        assertEquals("  Dique   Inventado 433 ", p.estado.value!!.nombre, "conserva lo escrito")
        assertTrue(p.estado.value!!.leyendasDeDatos.isEmpty())

        p.cambiarDatos(CampoDeDatos.NOMBRE, "Dique Editado")
        runCurrent()
        assertTrue(p.estado.value!!.puedeGuardarDatos)
        assertEquals(listOf(LEYENDA_CAMBIO_DE_NOMBRE_O_DIRECCION), p.estado.value!!.leyendasDeDatos, "RF-61b")
    }

    @Test
    fun el_telefono_vacio_se_permite_y_se_manda_como_cero() = runTest {
        val (t, p) = abierto(conDatos)
        p.cambiarDatos(CampoDeDatos.TELEFONO, "")
        runCurrent()
        assertTrue(p.estado.value!!.puedeGuardarDatos)
        assertEquals(listOf(LEYENDA_SIN_TELEFONO), p.estado.value!!.leyendasDeDatos)
        p.guardarDatos()
        runCurrent()
        assertEquals(listOf(id5 to DatosNormalizados("Dique Inventado 433", "Calle Inventada 1", "0")), t.datos)
    }

    @Test
    fun un_dato_invalido_se_marca_en_su_campo_y_no_deja_guardar() = runTest {
        val (t, p) = abierto(conDatos)
        p.cambiarDatos(CampoDeDatos.NOMBRE, "   ")
        p.cambiarDatos(CampoDeDatos.TELEFONO, "291-abc")
        runCurrent()
        assertEquals(setOf(CampoDeDatos.NOMBRE, CampoDeDatos.TELEFONO), p.estado.value!!.erroresDeDatos.keys)
        assertEquals("Falta el nombre del consultorio", p.estado.value!!.erroresDeDatos[CampoDeDatos.NOMBRE])
        assertFalse(p.estado.value!!.puedeGuardarDatos)
        assertTrue(p.estado.value!!.hayCambiosSinGuardar, "lo escrito cuenta como cambio aunque no sea válido")
        p.guardarDatos()
        runCurrent()
        assertTrue(t.datos.isEmpty())
    }

    @Test
    fun los_datos_cuentan_para_cambios_sin_guardar_y_para_guardando() = runTest {
        val (t, p) = abierto(conDatos)
        p.cambiarDatos(CampoDeDatos.DIRECCION, "Calle Inventada 2")
        runCurrent()
        assertTrue(p.estado.value!!.hayCambiosSinGuardar)
        var salio = false
        t.cambios.antesDeSalir { salio = true }
        assertEquals("Hay cambios sin guardar en «Dique Inventado 433». ¿Descartarlos?", p.pregunta.value?.texto)
        p.cancelar()
        assertFalse(salio)

        p.guardarDatos()
        runCurrent()
        assertEquals(listOf(id5 to DatosNormalizados("Dique Inventado 433", "Calle Inventada 2", "2914550000")), t.datos)
        val e = p.estado.value!!
        assertTrue(e.guardando)
        assertTrue(e.guardandoDatos)
        assertFalse(e.puedeEditarDatos)
        assertEquals(setOf(id5), p.enCurso.value)
        p.guardarDatos(); p.guardar(); p.pedirQuitarIcono()
        runCurrent()
        assertEquals(1, t.datos.size, "RF-14: un guardado por vez")
        assertTrue(t.estilos.isEmpty())
        assertNull(p.pregunta.value)
        assertFalse(p.estado.value!!.hayCambiosSinGuardar, "lo que se está guardando no es un cambio sin guardar")

        t.filas.value = listOf(conDatos.copy(direccion = "Calle Inventada 2"))
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_DATOS, true, "Datos de «Dique Inventado 433» guardados en turnos."))
        runCurrent()
        assertEquals("Datos de «Dique Inventado 433» guardados en turnos." to false, t.mostrados.single())
        assertEquals(emptySet(), p.enCurso.value)
        assertFalse(p.estado.value!!.guardandoDatos)
        assertFalse(p.estado.value!!.hayCambiosSinGuardar)
        assertFalse(p.estado.value!!.puedeGuardarDatos, "muestra lo que devolvió turnos")
    }

    @Test
    fun un_rechazo_de_los_datos_conserva_lo_escrito_y_marca_el_campo_de_turnos() = runTest {
        val (t, p) = abierto(conDatos)
        p.cambiarDatos(CampoDeDatos.TELEFONO, "29145500001")
        p.guardarDatos()
        runCurrent()
        val texto = "Turnos no aceptó el teléfono: El teléfono tiene que tener solo números (hasta 15)."
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_DATOS, false, texto, campoDeDatos = CampoDeDatos.TELEFONO))
        runCurrent()
        assertEquals(texto to true, t.mostrados.single())
        assertEquals("29145500001", p.estado.value!!.telefono, "RF-59: conserva lo escrito")
        assertEquals(mapOf(CampoDeDatos.TELEFONO to texto), p.estado.value!!.erroresDeDatos)
        assertTrue(p.estado.value!!.puedeGuardarDatos, "deja reintentar")
        assertTrue(p.estado.value!!.hayCambiosSinGuardar)

        p.cambiarDatos(CampoDeDatos.TELEFONO, "2914550002")
        runCurrent()
        assertEquals(emptyMap(), p.estado.value!!.erroresDeDatos, "al cambiar el campo se va la marca de turnos")
    }

    @Test
    fun restablecer_los_colores_de_la_app_no_pide_nada_a_turnos() = runTest {
        val (t, p) = abierto(conDatos)
        p.restablecerColores()
        runCurrent()
        assertEquals(COLORES_INICIALES_DE_LA_APP, p.estado.value!!.valores)
        assertTrue(p.estado.value!!.hayCambiosSinGuardar, "queda para «Guardar estilo»")
        assertNull(p.pregunta.value, "no pregunta (no es «Volver al estilo por defecto»)")
        assertTrue(t.estilos.isEmpty() && t.datos.isEmpty())

        val (_, sin) = abierto(sinEstilo, id = id6)
        sin.restablecerColores()
        runCurrent()
        assertFalse(sin.estado.value!!.hayCambiosSinGuardar, "sin estilo propio ya arranca con esos colores (RF-61c)")
    }

    @Test
    fun abrir_con_lo_pendiente_del_alta_lo_deja_como_cambio_sin_guardar() = runTest {
        val (t, p) = abierto(conDatos, sinEstilo)
        val estilo = COLORES_INICIALES_DE_LA_APP.copy(primario = "#7b1fa2")
        p.abrirConPendiente(id6, estilo, ImagenDelAlta("logo.png", png))
        runCurrent()
        val e = p.estado.value!!
        assertEquals(id6, e.consultorio.id)
        assertEquals(estilo, e.valores)
        assertEquals("logo.png", e.imagen?.nombre)
        assertTrue(e.imagen!!.valida)
        assertTrue(e.hayCambiosSinGuardar)
        assertTrue(e.puedeGuardar && e.puedeSubir, "RF-65: se reintenta con «Guardar estilo» y «Subir ícono»")
        assertTrue(t.estilos.isEmpty() && t.subidas.isEmpty(), "no se manda solo")

        // Solo la imagen: el estilo queda como lo tiene turnos.
        p.abrirConPendiente(id5, null, ImagenDelAlta("otro.png", png))
        assertEquals(PreguntaDelEstilo("Hay cambios sin guardar en «Rincón Inventado 615». ¿Descartarlos?", "Descartar", "Seguir editando"), p.pregunta.value)
        p.confirmar()
        runCurrent()
        assertEquals(id5, p.estado.value!!.consultorio.id)
        assertEquals("#111111", p.estado.value!!.valores.primario)
        assertEquals("otro.png", p.estado.value!!.imagen?.nombre)
    }

    @Test
    fun cambiar_el_activo_con_cambios_pregunta_primero_y_con_un_guardado_en_curso_no_deja() = runTest {
        val (t, p) = abierto(conDatos, sinEstilo)
        var siguio = 0
        assertTrue(p.antesDeCambiarActivo(id5) { siguio++ })
        assertEquals(1, siguio, "sin cambios sigue directo")

        p.cambiarDatos(CampoDeDatos.NOMBRE, "Dique Editado")
        assertTrue(p.antesDeCambiarActivo(id6) { siguio++ })
        assertEquals(2, siguio, "otro consultorio, no el abierto: sigue")
        assertTrue(p.antesDeCambiarActivo(id5) { siguio++ })
        assertEquals(PreguntaDelEstilo("Hay cambios sin guardar en «Dique Inventado 433». ¿Descartarlos?", "Descartar", "Seguir editando"), p.pregunta.value)
        assertEquals(2, siguio)
        p.cancelar()
        assertEquals(2, siguio, "«Seguir editando» no sigue")
        p.antesDeCambiarActivo(id5) { siguio++ }
        p.confirmar()
        runCurrent()
        assertEquals(3, siguio, "con «Descartar» sigue con la confirmación de la 007")
        assertEquals("Dique Inventado 433", p.estado.value!!.nombre, "se descartó")

        p.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#222222")
        p.guardar()
        runCurrent()
        assertFalse(p.antesDeCambiarActivo(id5) { siguio++ }, "RF-56c: con un guardado en curso no deja")
        assertNull(p.pregunta.value)
        t.responder(AvisoDeEstilo(id5, AccionDeEstilo.GUARDAR_ESTILO, true, "Estilo de «Dique Inventado 433» guardado en turnos."))
        runCurrent()
        assertTrue(p.antesDeCambiarActivo(id5) { siguio++ })
        assertEquals(4, siguio)

        t.externo.value = setOf(id6)
        runCurrent()
        assertFalse(p.antesDeCambiarActivo(id6) { siguio++ }, "los pasos 2 y 3 de un alta también son un guardado en curso")
        assertEquals(setOf(id6), p.enCurso.value, "la fila nueva con «Guardando…»")
        assertEquals(4, siguio)
    }
}
