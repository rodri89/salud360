package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.DefinicionArmada
import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.hcgeneral.EstadoConfigHc
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.TipoConsultaHc

/**
 * Spec 107 (RF-4, RF-10, RF-11, RF-30, RF-31): la HC de odontología armada con el [perfil] del médico, aparte de la de
 * clínica (`armarDefinicion`, plan D1: esa suma telemedicina, HC digitalizada y legadas, y muestra lo de afuera).
 *
 * - Tipos: los de la [catalogo] base (hoy uno solo, `consulta`, con la pestaña de datos del paciente), como hoy y sin grupos;
 *   sus secciones son las del perfil con tipo `control` ([TipoConsultaHc.CONSULTA], plan D2), en orden y de todas las
 *   pestañas, cada una una vez (la primera vez que aparece, con ese nombre).
 * - Secciones de la definición: solo esas, con el nombre del perfil. **Nunca** una que no esté en el perfil, ni para leer
 *   (RF-11): sin perfil, ninguna (RF-31).
 * - Lo que el perfil tiene y la app no sabe mostrar se omite y se lista en [DefinicionArmada.desconocidas] (RF-4).
 */
fun armarDefinicionOdontologia(catalogo: CatalogoHc, perfil: PerfilHc?): DefinicionArmada {
    val delPerfil = perfil?.pestanias.orEmpty()
        .flatMap { it.secciones }
        .filter { TipoConsultaHc.CONSULTA in it.tipos }
        .distinctBy { it.seccion }
    val conocidas = delPerfil.mapNotNull { s -> catalogo.seccion(s.seccion)?.let { it.def.copy(titulo = s.nombre) } }
    val desconocidas = perfil?.pestanias.orEmpty()
        .flatMap { p -> p.secciones.map { it.seccion } }
        .filter { catalogo.seccion(it) == null }
        .distinct()
    val ids = conocidas.map { it.id }
    val base = catalogo.base
    val definicion = base.copy(
        tiposConsulta = base.tiposConsulta.map { it.copy(secciones = ids, grupos = emptyList()) },
        secciones = conocidas,
    )
    return DefinicionArmada(definicion, sinPerfil = perfil == null, desconocidas = desconocidas)
}

/**
 * Odontología según el [estado] de la configuración del médico (RF-1 a RF-3, RF-30), con los mismos estados que clínica.
 * Sin perfil y la primera vez sin la configuración, la consulta queda sin secciones (RF-11, RF-31): lo guardado no se borra,
 * solo no se muestra. Con perfil se ofrece el tipo `consulta` aunque no tenga grupos ([DefinicionResuelta.tiposSinGrupos]).
 */
fun resolverDefinicionOdontologia(catalogo: CatalogoHc, estado: EstadoConfigHc): DefinicionResuelta {
    val armada = armarDefinicionOdontologia(catalogo, (estado as? EstadoConfigHc.ConPerfil)?.perfil)
    return DefinicionResuelta(
        definicion = armada.definicion,
        sinPerfil = estado is EstadoConfigHc.SinPerfil,
        primeraVezSinConexion = estado as? EstadoConfigHc.PrimeraVezSinConexion,
        desconocidas = armada.desconocidas,
        porPerfil = true,
        tiposSinGrupos = true,
        muestraFueraDelPerfil = catalogo.muestraFueraDelPerfil,
    )
}
