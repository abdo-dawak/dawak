package com.abdo.dawak.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abdo.dawak.data.Clinical
import com.abdo.dawak.data.DawakRepository
import com.abdo.dawak.data.Drug
import com.abdo.dawak.data.Ingredient
import com.abdo.dawak.data.IngredientUse
import com.abdo.dawak.data.Warning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val loading: Boolean = true,
    val drug: Drug? = null,
    val clinical: Clinical = Clinical(),
    val ingredients: List<Ingredient> = emptyList(),
    val ingredientUses: List<IngredientUse> = emptyList(),
    val favorite: Boolean = false,
    val error: Boolean = false,
    val showUs: Boolean = false,
    val clinicalError: Boolean = false,
    /** A withdrawn substance, a restriction abroad, or a product that is cancelled or an illegal import. */
    val warning: Warning? = null,
)

class DetailViewModel(
    private val repo: DawakRepository,
    private val id: Long,
    showUs: Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailUiState(showUs = showUs))
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    init { load() }

    private fun load() {
        viewModelScope.launch {
            try {
                val drug = repo.drug(id)
                if (drug == null) {
                    _state.update { it.copy(loading = false, error = true) }
                    return@launch
                }
                val clinical = try {
                    repo.clinical(id)
                } catch (e: Exception) {
                    _state.update { it.copy(clinicalError = true) }
                    Clinical()
                }
                _state.update {
                    it.copy(
                        loading = false,
                        drug = drug,
                        clinical = clinical,
                        ingredients = runCatching { repo.ingredients(id) }.getOrDefault(emptyList()),
                        ingredientUses = runCatching { repo.ingredientUses(id) }.getOrDefault(emptyList()),
                        favorite = repo.isFavorite(drug.key),
                        warning = runCatching { repo.warning(id) }.getOrNull(),
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = true) }
            }
        }
    }

    fun toggleFavorite() {
        val key = _state.value.drug?.key ?: return
        viewModelScope.launch {
            val now = repo.toggleFavorite(key)
            _state.update { it.copy(favorite = now) }
        }
    }
}
