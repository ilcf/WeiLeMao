package com.ilcf.weilemao.ui.screen.templates

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.TemplateItemDraft
import com.ilcf.weilemao.data.TemplateRepository
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.entity.ChecklistTemplateItem
import kotlinx.coroutines.launch

/** 模板编辑。templateId = 0 是新建 */
class TemplateEditViewModel(
    private val templateId: Long,
    private val repository: TemplateRepository,
    checklistDao: ChecklistDao,
) : ViewModel() {

    val isNew = templateId == 0L

    var name by mutableStateOf("")
        private set
    var items by mutableStateOf<List<TemplateItemDraft>>(emptyList())
        private set

    private var savedName = ""
    private var savedItems: List<TemplateItemDraft> = emptyList()
    private var originalItems: List<ChecklistTemplateItem> = emptyList()

    /** 新加条目的临时编号，用负数，和数据库 id 不会撞 */
    private var nextNewKey = -1L

    var loaded by mutableStateOf(isNew)
        private set
    var saving by mutableStateOf(false)
        private set
    var nameError by mutableStateOf(false)
        private set

    val hasChanges: Boolean get() = loaded && (name != savedName || items != savedItems)

    init {
        if (isNew) {
            items = listOf(newDraft())
            savedItems = items
        } else {
            viewModelScope.launch {
                name = checklistDao.getTemplateById(templateId)?.name.orEmpty()
                originalItems = checklistDao.getTemplateItems(templateId)
                items = originalItems.map {
                    TemplateItemDraft(
                        key = it.id,
                        existingId = it.id,
                        text = it.text,
                        requiresPhoto = it.requiresPhoto,
                        perCat = it.perCat,
                    )
                }
                savedName = name
                savedItems = items
                loaded = true
            }
        }
    }

    private fun newDraft() = TemplateItemDraft(
        key = nextNewKey--,
        existingId = null,
        text = "",
        requiresPhoto = false,
        perCat = false,
    )

    fun updateName(value: String) {
        name = value
        if (value.isNotBlank()) nameError = false
    }

    fun updateItem(key: Long, transform: TemplateItemDraft.() -> TemplateItemDraft) {
        items = items.map { if (it.key == key) it.transform() else it }
    }

    fun addItem() {
        items = items + newDraft()
    }

    fun removeItem(key: Long) {
        items = items.filterNot { it.key == key }
    }

    fun moveUp(key: Long) {
        val index = items.indexOfFirst { it.key == key }
        if (index > 0) items = items.toMutableList().apply { add(index - 1, removeAt(index)) }
    }

    fun moveDown(key: Long) {
        val index = items.indexOfFirst { it.key == key }
        if (index in 0 until items.lastIndex) items = items.toMutableList().apply { add(index + 1, removeAt(index)) }
    }

    fun save(onSaved: () -> Unit) {
        if (saving) return
        if (name.isBlank()) {
            nameError = true
            return
        }
        saving = true
        viewModelScope.launch {
            repository.saveTemplate(templateId, name, items, originalItems)
            savedName = name
            savedItems = items
            saving = false
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteTemplate(templateId)
            onDeleted()
        }
    }
}
