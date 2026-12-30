package com.salud360.core.data.admin

import com.salud360.core.data.consultorio.AVISO_REACTIVACION_PREVIA
import com.salud360.core.data.consultorio.COLORES_INICIALES_DE_LA_APP
import com.salud360.core.data.consultorio.CampoDeDatos
import com.salud360.core.data.consultorio.CampoDelEstilo
import com.salud360.core.data.consultorio.TEXTO_COLOR_INVALIDO
import com.salud360.core.data.consultorio.TipoDeLetra
import com.salud360.core.data.consultorio.ValoresDelEstilo
import com.salud360.core.data.repos.AltaCompleta
import com.salud360.core.data.repos.ImagenDelAlta
import com.salud360.core.data.repos.ResultadoDelAlta
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CompletableDeferred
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
 * Spec 010, cambio del 2026-12-28 (T19; RF-62, RF-63, RF-63b, RF-64b, RF-64c, RF-65, RF-66b): el formulario del alta con ícono
 * y colores, sin Compose. `EdicionDeConsultorios` falso con `CompletableDeferred`; tiempo virtual; datos inventados.
 */
class FormularioDeAltaTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13) +
        "IHDR".encodeToByteArray() + byteArrayOf(0, 0, 1, 44, 0, 0, 1, 44, 8, 6, 0, 0, 0) + ByteArray(16)
    private val gif = "GIF89a".encodeToByteArray() + ByteArray(20)

    private val activo = Consultorio(TobbIds.consultorio(5), "Dique Inventado 433", "Calle Inventada 1", "2914550000")
    private val inactivo = Consultorio(TobbIds.consultorio(6), "Rincón Inventado 615", "Calle Inventada 2", "2914550001", activo = false)

    private class Edicion {
        val consultorios = MutableStateFlow<List<Consultorio>>(emptyList())
        val conexion = MutableStateFlow(true)
        val agregandoExterno = MutableStateFlow(false)
        val altas = mutableListOf<AltaCompleta>()
        var respuesta = CompletableDeferred<ResultadoDelAlta>()
        /** Lo que hace `EdicionDeConsultorios` en cuanto responde el paso 1. */
        var alCrear: (suspend (Consultorio) -> Unit)? = null
        var actualizados = 0

        /** Como `EdicionDeConsultorios`: con el paso 1 hecho avisa enseguida y después termina con [r]. */
        suspend fun terminar(r: ResultadoDelAlta) {
            r.consultorio?.let { alCrear!!(it) }
            respuesta.complete(r)
        }
        val pendientes = mutableListOf<Triple<Id, ValoresDelEstilo?, ImagenDelAlta?>>()
        val mostrados = mutableListOf<Pair<String, Boolean>>()
        val cambios = CambiosSinGuardar()
    }

    private fun TestScope.formulario(e: Edicion) = FormularioDeAlta(
        scope = backgroundScope,
        consultorios = e.consultorios,
        elegibles = { e.consultorios.value.filter { it.activo } },
        conexion = e.conexion,
        agregar = { alta, alCrear -> if (e.agregandoExterno.value) null else { e.altas += alta; e.alCrear = alCrear; e.respuesta } },
        agregandoExterno = e.agregandoExterno,
        abrirConPendiente = { id, estilo, imagen -> e.pendientes += Triple(id, estilo, imagen) },
        avisar = { texto, error -> e.mostrados += texto to error },
        actualizar = { e.actualizados++ },
        cambiosSinGuardar = e.cambios,
    ).also { runCurrent() }

    private fun FormularioDeAlta.cargar(nombre: String = "Consultorio Nuevo Inventado", direccion: String = "Calle Inventada 9", telefono: String = "291 455-0009") {
        cambiarDato(CampoDeDatos.NOMBRE, nombre)
        cambiarDato(CampoDeDatos.DIRECCION, direccion)
        cambiarDato(CampoDeDatos.TELEFONO, telefono)
    }

    private fun resultado(c: Consultorio?, estilo: ValoresDelEstilo? = null, imagen: ImagenDelAlta? = null, duplicado: Boolean = false) =
        ResultadoDelAlta(c, reactivado = false, estiloPendiente = estilo, imagenPendiente = imagen, texto = "x", ok = estilo == null && imagen == null && c != null, duplicado = duplicado)

    @Test
    fun arranca_con_los_colores_iniciales_y_sin_aviso_de_contraste() = runTest {
        val f = formulario(Edicion())
        val e = f.estado.value
        assertEquals(COLORES_INICIALES_DE_LA_APP, e.valores)
        assertEquals(emptyList(), e.avisosDeContraste)
        assertEquals(emptyMap(), e.erroresDeColor)
        assertFalse(e.estiloTocado)
        assertFalse(e.tieneAlgoCargado)
        assertFalse(e.puedeAgregar)
        assertEquals(listOf("", "", ""), listOf(e.nombre, e.direccion, e.telefono))
    }

    @Test
    fun un_color_invalido_no_deja_agregar_hasta_corregirlo_o_restablecer() = runTest {
        val f = formulario(Edicion())
        f.cargar()
        runCurrent()
        assertTrue(f.estado.value.puedeAgregar)
        f.cambiarColor(CampoDelEstilo.COLOR_TITULO, "#fff")
        runCurrent()
        assertEquals(mapOf(CampoDelEstilo.COLOR_TITULO to TEXTO_COLOR_INVALIDO), f.estado.value.erroresDeColor)
        assertFalse(f.estado.value.puedeAgregar, "RF-63b")
        f.restablecerColores()
        runCurrent()
        assertEquals(COLORES_INICIALES_DE_LA_APP, f.estado.value.valores)
        assertTrue(f.estado.value.puedeAgregar)
    }

    @Test
    fun el_telefono_es_obligatorio_en_el_alta() = runTest {
        val f = formulario(Edicion())
        f.cargar(telefono = "")
        runCurrent()
        assertFalse(f.estado.value.puedeAgregar)
        assertNull(f.estado.value.avisoDelTelefono)
        f.cambiarDato(CampoDeDatos.TELEFONO, "291-abc")
        runCurrent()
        assertEquals(AVISO_TELEFONO, f.estado.value.avisoDelTelefono)
        assertFalse(f.estado.value.puedeAgregar)
    }

    @Test
    fun sin_conexion_no_deja_agregar() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        e.conexion.value = false
        runCurrent()
        assertFalse(f.estado.value.puedeAgregar)
        f.agregar()
        runCurrent()
        assertTrue(e.altas.isEmpty())
    }

    @Test
    fun avisa_antes_si_hay_un_inactivo_con_ese_nombre() = runTest {
        val e = Edicion().apply { consultorios.value = listOf(activo, inactivo) }
        val f = formulario(e)
        f.cargar(nombre = "  RINCÓN   Inventado 615 ")
        runCurrent()
        assertEquals(AVISO_REACTIVACION_PREVIA, f.estado.value.avisoDeReactivacionPrevia)
        assertTrue(f.estado.value.puedeAgregar, "es solo un aviso")
        f.cambiarDato(CampoDeDatos.NOMBRE, "Dique Inventado 433")
        runCurrent()
        assertNull(f.estado.value.avisoDeReactivacionPrevia, "con un activo del mismo nombre es duplicado, no reactivación")
    }

    @Test
    fun tiene_algo_cargado_con_un_dato_el_estilo_tocado_o_una_imagen() = runTest {
        val f = formulario(Edicion())
        f.cambiarDato(CampoDeDatos.DIRECCION, "Calle")
        runCurrent()
        assertTrue(f.estado.value.tieneAlgoCargado)
        f.cambiarDato(CampoDeDatos.DIRECCION, "   ")
        runCurrent()
        assertFalse(f.estado.value.tieneAlgoCargado, "solo espacios no es un dato")

        f.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "2C7B90")
        runCurrent()
        assertFalse(f.estado.value.estiloTocado, "otra forma de escribir el mismo color no es tocarlo")
        assertFalse(f.estado.value.tieneAlgoCargado)
        f.cambiarTipoDeLetra(TipoDeLetra.GEORGIA)
        runCurrent()
        assertTrue(f.estado.value.estiloTocado)
        assertTrue(f.estado.value.tieneAlgoCargado)
        f.restablecerColores()
        runCurrent()
        assertFalse(f.estado.value.tieneAlgoCargado)

        f.elegirImagen("logo.png", png, sePudoAbrir = true)
        runCurrent()
        assertTrue(f.estado.value.tieneAlgoCargado)
        assertTrue(f.estado.value.imagen!!.valida)
        f.descartarImagen()
        runCurrent()
        assertFalse(f.estado.value.tieneAlgoCargado)
    }

    @Test
    fun una_imagen_invalida_no_se_manda_y_la_que_no_se_puede_abrir_queda_rechazada() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.elegirImagen("rota.png", png, sePudoAbrir = false)
        runCurrent()
        assertEquals("La imagen está dañada o no se puede abrir.", f.estado.value.imagen!!.aviso)
        assertTrue(f.estado.value.puedeAgregar, "el alta puede seguir sin ícono")
        f.elegirImagen("a.gif", gif, sePudoAbrir = true)
        f.agregar()
        runCurrent()
        assertNull(e.altas.single().imagen, "una imagen inválida no se sube")
    }

    @Test
    fun agregar_manda_todo_y_un_segundo_toque_no_hace_nada() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#7b1fa2")
        f.elegirImagen("logo.png", png, sePudoAbrir = true)
        f.agregar()
        runCurrent()
        val alta = e.altas.single()
        assertEquals(listOf("Consultorio Nuevo Inventado", "Calle Inventada 9", "291 455-0009"), listOf(alta.nombre, alta.direccion, alta.telefono))
        assertEquals(COLORES_INICIALES_DE_LA_APP.copy(primario = "#7b1fa2"), alta.estilo)
        assertEquals("logo.png", alta.imagen?.nombre)
        assertTrue(f.estado.value.agregando, "«Agregando…»")
        assertFalse(f.estado.value.puedeAgregar)
        f.agregar()
        runCurrent()
        assertEquals(1, e.altas.size, "RF-64b: el segundo toque no hace nada")

        e.terminar(resultado(Consultorio(TobbIds.consultorio(20), "Consultorio Nuevo Inventado")))
        runCurrent()
        assertFalse(f.estado.value.agregando)
    }

    @Test
    fun con_un_alta_en_curso_en_otro_lado_tampoco_deja_agregar() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        e.agregandoExterno.value = true
        runCurrent()
        assertTrue(f.estado.value.agregando)
        assertFalse(f.estado.value.puedeAgregar)
    }

    @Test
    fun se_vacia_solo_si_el_paso_1_salio_bien() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.cambiarTipoDeLetra(TipoDeLetra.VERDANA)
        f.elegirImagen("logo.png", png, sePudoAbrir = true)
        f.agregar()
        runCurrent()
        e.terminar(resultado(null))
        runCurrent()
        val antes = f.estado.value
        assertEquals("Consultorio Nuevo Inventado", antes.nombre, "RF-65, RF-67: falla del paso 1, se conserva todo")
        assertEquals(TipoDeLetra.VERDANA, antes.valores.tipoDeLetra)
        assertEquals("logo.png", antes.imagen?.nombre)
        assertTrue(e.pendientes.isEmpty())

        e.respuesta = CompletableDeferred()
        f.agregar()
        runCurrent()
        e.terminar(resultado(Consultorio(TobbIds.consultorio(20), "Consultorio Nuevo Inventado")))
        runCurrent()
        val despues = f.estado.value
        assertEquals(listOf("", "", ""), listOf(despues.nombre, despues.direccion, despues.telefono))
        assertEquals(COLORES_INICIALES_DE_LA_APP, despues.valores)
        assertNull(despues.imagen)
        assertFalse(despues.tieneAlgoCargado)
        assertTrue(e.pendientes.isEmpty(), "sin nada pendiente no abre el editor")
    }

    @Test
    fun con_falla_del_paso_2_o_3_abre_el_editor_de_ese_consultorio_con_lo_pendiente() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.agregar()
        runCurrent()
        val estilo = COLORES_INICIALES_DE_LA_APP.copy(primario = "#7b1fa2")
        val imagen = ImagenDelAlta("logo.png", png)
        e.terminar(resultado(Consultorio(TobbIds.consultorio(20), "Consultorio Nuevo Inventado"), estilo, imagen))
        runCurrent()
        assertEquals(listOf(Triple<Id, ValoresDelEstilo?, ImagenDelAlta?>(TobbIds.consultorio(20), estilo, imagen)), e.pendientes)
        assertFalse(f.estado.value.tieneAlgoCargado, "el paso 1 salió: el formulario se vacía")
    }

    @Test
    fun se_vacia_con_el_paso_1_y_queda_bloqueado_hasta_terminar_sin_preguntar_al_salir() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.cambiarTipoDeLetra(TipoDeLetra.GEORGIA)
        f.elegirImagen("logo.png", png, sePudoAbrir = true)
        f.agregar()
        runCurrent()

        // Antes del paso 1: lo cargado se ve, pero no se puede tocar; salir no pregunta ni descarta (el alta ya salió).
        f.cambiarDato(CampoDeDatos.NOMBRE, "Otro")
        f.cambiarColor(CampoDelEstilo.COLOR_PRIMARIO, "#000000")
        f.restablecerColores()
        f.descartarImagen()
        runCurrent()
        assertEquals("Consultorio Nuevo Inventado", f.estado.value.nombre, "bloqueado mientras se agrega")
        assertEquals(TipoDeLetra.GEORGIA, f.estado.value.valores.tipoDeLetra)
        assertEquals("logo.png", f.estado.value.imagen?.nombre)
        var salio = false
        e.cambios.antesDeSalir { salio = true }
        assertTrue(salio)
        assertNull(f.pregunta.value, "no pregunta por un alta que ya se mandó")
        assertEquals("Consultorio Nuevo Inventado", f.estado.value.nombre, "ni la descarta")

        // Paso 1 hecho: se vacía enseguida, aunque falten los pasos 2 y 3.
        val c = Consultorio(TobbIds.consultorio(20), "Consultorio Nuevo Inventado")
        e.alCrear!!(c)
        runCurrent()
        assertFalse(f.estado.value.tieneAlgoCargado, "RF-64: vacío con el paso 1")
        assertTrue(f.estado.value.agregando, "los pasos 2 y 3 siguen")
        f.cambiarDato(CampoDeDatos.NOMBRE, "Otro")
        runCurrent()
        assertEquals("", f.estado.value.nombre, "sigue bloqueado hasta terminar")
        var salio2 = false
        e.cambios.antesDeSalir { salio2 = true }
        assertTrue(salio2)
        assertNull(f.pregunta.value)

        // Al terminar, lo pendiente abre el editor y el formulario vuelve a ser editable.
        val estilo = COLORES_INICIALES_DE_LA_APP.copy(tipoDeLetra = TipoDeLetra.GEORGIA)
        e.respuesta.complete(resultado(c, estilo = estilo))
        runCurrent()
        assertEquals(listOf(Triple<Id, ValoresDelEstilo?, ImagenDelAlta?>(c.id, estilo, null)), e.pendientes)
        assertFalse(f.estado.value.agregando)
        f.cambiarDato(CampoDeDatos.NOMBRE, "Otro")
        runCurrent()
        assertEquals("Otro", f.estado.value.nombre)
    }

    @Test
    fun un_duplicado_de_turnos_en_el_paso_1_vuelve_a_traer_el_catalogo_y_conserva_todo() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.agregar()
        runCurrent()
        e.terminar(resultado(null, duplicado = true))
        runCurrent()
        assertEquals(1, e.actualizados, "007 RF-37")
        assertEquals("Consultorio Nuevo Inventado", f.estado.value.nombre)

        e.respuesta = CompletableDeferred()
        f.agregar()
        runCurrent()
        e.terminar(resultado(null))
        runCurrent()
        assertEquals(1, e.actualizados, "otro motivo (sin conexión, etc.) no actualiza")
    }

    @Test
    fun el_duplicado_local_de_la_007_sigue_avisando_sin_pedir_a_turnos() = runTest {
        val e = Edicion().apply { consultorios.value = listOf(activo) }
        val f = formulario(e)
        f.cargar(nombre = "dique  inventado 433")
        f.agregar()
        runCurrent()
        assertTrue(e.altas.isEmpty())
        assertEquals(listOf("Ya existe el consultorio «Dique Inventado 433»" to true), e.mostrados)
        assertEquals("dique  inventado 433", f.estado.value.nombre, "conserva lo escrito")
        assertFalse(f.estado.value.agregando)
    }

    @Test
    fun actualizar_la_lista_no_vacia_el_formulario() = runTest {
        val e = Edicion()
        val f = formulario(e)
        f.cargar()
        f.elegirImagen("logo.png", png, sePudoAbrir = true)
        e.consultorios.value = listOf(activo, inactivo)
        runCurrent()
        assertEquals("Consultorio Nuevo Inventado", f.estado.value.nombre)
        assertEquals("logo.png", f.estado.value.imagen?.nombre)
    }

    // ---------- CambiosSinGuardar con dos guardias (RF-15, RF-64c) ----------

    @Test
    fun salir_con_el_alta_cargada_pregunta_y_solo_con_descartar_sigue() = runTest {
        val e = Edicion()
        val f = formulario(e)
        var salio = 0
        e.cambios.antesDeSalir { salio++ }
        assertEquals(1, salio, "vacío no pregunta")

        f.cambiarDato(CampoDeDatos.NOMBRE, "Consultorio Nuevo Inventado")
        runCurrent()
        e.cambios.antesDeSalir { salio++ }
        assertEquals(PreguntaDelEstilo("Hay un consultorio nuevo sin agregar. ¿Descartarlo?", "Descartar", "Seguir editando"), f.pregunta.value)
        f.cancelar()
        assertEquals(1, salio, "«Seguir editando»")
        assertEquals("Consultorio Nuevo Inventado", f.estado.value.nombre)

        e.cambios.antesDeSalir { salio++ }
        f.confirmar()
        runCurrent()
        assertEquals(2, salio)
        assertNull(f.pregunta.value)
        assertFalse(f.estado.value.tieneAlgoCargado, "se descartó")
    }

    @Test
    fun con_el_editor_y_el_alta_pregunta_por_cada_uno_que_tenga_algo() = runTest {
        val e = Edicion()
        val f = formulario(e)
        val preguntasDelEditor = mutableListOf<() -> Unit>()
        val editor: (() -> Unit) -> Unit = { seguir -> preguntasDelEditor += seguir }
        e.cambios.registrar(CambiosSinGuardar.EDITOR, editor)
        f.cambiarDato(CampoDeDatos.NOMBRE, "Consultorio Nuevo Inventado")
        runCurrent()
        var salio = false
        e.cambios.antesDeSalir { salio = true }
        assertEquals(1, preguntasDelEditor.size, "primero el editor")
        assertNull(f.pregunta.value)
        preguntasDelEditor.single().invoke() // «Descartar» en el editor
        assertEquals("Hay un consultorio nuevo sin agregar. ¿Descartarlo?", f.pregunta.value?.texto, "después el alta")
        assertFalse(salio)
        f.confirmar()
        assertTrue(salio)

        // Un guardián nuevo del mismo tipo reemplaza al anterior (un `AdminViewModel` nuevo antes de que se limpie el viejo).
        var nuevo = 0
        e.cambios.registrar(CambiosSinGuardar.EDITOR) { seguir -> nuevo++; seguir() }
        e.cambios.soltar(editor)
        e.cambios.antesDeSalir { }
        assertEquals(1, nuevo)
        assertEquals(1, preguntasDelEditor.size, "el viejo ya no pregunta")

        f.soltar()
        f.cambiarDato(CampoDeDatos.NOMBRE, "Otro Inventado")
        runCurrent()
        var sinAlta = false
        e.cambios.antesDeSalir { sinAlta = true }
        assertTrue(sinAlta, "suelto, el alta no pregunta")
    }
}
