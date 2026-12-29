package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.MotivoDeIcono
import com.salud360.core.data.consultorio.TEXTO_COLOR_INVALIDO
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.VALORES_POR_DEFECTO_DEL_FORMULARIO
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.repos.AccionDeEstilo
import com.salud360.core.data.repos.AvisoDeEstilo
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
        assertEquals(VALORES_POR_DEFECTO_DEL_FORMULARIO, p.estado.value!!.valores)
        assertEquals("Sin estilo propio (estilo por defecto)", p.estado.value!!.leyenda)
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
        assertEquals("Inactivo: activalo para cambiar el estilo o el ícono", e.leyendaInactivo)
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
        assertEquals(VALORES_POR_DEFECTO_DEL_FORMULARIO, p.estado.value!!.valores, "lo descartado no vuelve")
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
}
