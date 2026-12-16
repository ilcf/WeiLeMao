package com.ilcf.weilemao.ui.screen.clients

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.ProfileRepository
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.Client
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 编辑页上的表单内容（和数据库实体分开：表单里只放用户能改的字段） */
data class ClientForm(
    val name: String = "",
    val phone: String = "",
    val wechatNickname: String = "",
    val note: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val defaultTemplateId: Long? = null,
)

private fun Client.toForm() = ClientForm(
    name = name,
    phone = phone,
    wechatNickname = wechatNickname,
    note = note,
    emergencyContactName = emergencyContactName,
    emergencyContactPhone = emergencyContactPhone,
    defaultTemplateId = defaultTemplateId,
)

/**
 * 客户新建/编辑。clientId = 0 是新建。
 *
 * 表单状态用 mutableStateOf：输入框每打一个字就更新，Compose 自动重画。
 * hasChanges 对比"当前表单"和"上次保存的表单"，决定返回时要不要问"放弃修改？"。
 */
class ClientEditViewModel(
    private val clientId: Long,
    private val repository: ProfileRepository,
    clientDao: ClientDao,
    checklistDao: ChecklistDao,
) : ViewModel() {

    val isNew = clientId == 0L

    var form by mutableStateOf(ClientForm())
        private set

    private var savedForm = ClientForm()
    private var original: Client? = null

    var loaded by mutableStateOf(isNew)
        private set

    var nameError by mutableStateOf(false)
        private set

    var saving by mutableStateOf(false)
        private set

    val templates: StateFlow<List<ChecklistTemplate>> = checklistDao.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hasChanges: Boolean get() = form != savedForm

    init {
        if (!isNew) {
            viewModelScope.launch {
                clientDao.getById(clientId)?.let { client ->
                    original = client
                    form = client.toForm()
                    savedForm = form
                }
                loaded = true
            }
        }
    }

    /** 用法：viewModel.update { copy(name = it) } */
    fun update(transform: ClientForm.() -> ClientForm) {
        form = form.transform()
        if (form.name.isNotBlank()) nameError = false
    }

    fun save(onSaved: (Long) -> Unit) {
        if (saving) return
        if (form.name.isBlank()) {
            nameError = true
            return
        }
        saving = true
        viewModelScope.launch {
            val base = original ?: Client(name = "")
            val id = repository.saveClient(
                base.copy(
                    name = form.name.trim(),
                    phone = form.phone.trim(),
                    wechatNickname = form.wechatNickname.trim(),
                    note = form.note.trim(),
                    emergencyContactName = form.emergencyContactName.trim(),
                    emergencyContactPhone = form.emergencyContactPhone.trim(),
                    defaultTemplateId = form.defaultTemplateId,
                ),
            )
            savedForm = form
            saving = false
            onSaved(id)
        }
    }
}
