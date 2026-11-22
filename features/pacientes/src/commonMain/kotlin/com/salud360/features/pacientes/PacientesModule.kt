package com.salud360.features.pacientes

import com.salud360.core.model.Id
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val pacientesFeatureModule = module {
    viewModel { (medicoId: Id?, traerCarteras: Boolean) -> PacientesListViewModel(get(), get(), get(), medicoId, traerCarteras) }
    viewModel { (pacienteId: Id?, vincularA: Id?) -> PacienteFormViewModel(get(), get(), pacienteId, vincularA) }
    viewModel { (pacienteId: Id, medicoId: Id, historias: List<Pair<String, String>>) -> PacienteDetalleViewModel(get(), get(), get(), pacienteId, medicoId, historias) }
}
