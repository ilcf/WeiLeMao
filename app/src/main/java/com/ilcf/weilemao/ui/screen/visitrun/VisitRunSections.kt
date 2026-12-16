@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.visitrun

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.DrinkingStatus
import com.ilcf.weilemao.data.entity.EatingStatus
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.SeenStatus
import com.ilcf.weilemao.data.entity.SpiritStatus
import com.ilcf.weilemao.data.entity.ToiletStatus
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import com.ilcf.weilemao.data.entity.VomitStatus
import com.ilcf.weilemao.ui.components.CatAvatar
import com.ilcf.weilemao.util.StatusText

/*
 * 执行页的各个区块。拆出来是为了让 VisitRunScreen 不至于几百行看不过来。
 */

/** 可折叠卡片：点标题展开/收起 */
@Composable
fun CollapsibleCard(
    title: String,
    initiallyExpanded: Boolean,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(if (expanded) "收起 ▲" else "展开 ▼", color = MaterialTheme.colorScheme.primary)
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
        }
    }
}

/** "标签：内容"，内容为空不显示 */
@Composable
fun InfoLine(label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** 入户须知 / 钥匙 / 家中须知 */
@Composable
fun HouseInfoContent(address: Address) {
    var showCode by remember { mutableStateOf(false) }
    InfoLine("入户须知", address.entryNotes)
    InfoLine("钥匙", listOf("状态：${address.keyStatus.label}", address.keyStorageNote).filter { it.isNotBlank() }.joinToString("\n"))
    if (address.doorCode.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text("门锁密码", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (showCode) address.doorCode else "••••",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            TextButton(onClick = { showCode = !showCode }) { Text(if (showCode) "隐藏" else "显示") }
        }
    }
    InfoLine("家中须知", address.homeNotes)
    if (address.entryNotes.isBlank() && address.homeNotes.isBlank() && address.doorCode.isBlank() && address.keyStorageNote.isBlank()) {
        Text("没有填写须知", color = MaterialTheme.colorScheme.outline)
    }
}

/** 每只猫的喂食、喂药说明 */
@Composable
fun CatCareContent(cats: List<Cat>, avatars: Map<Long, String>) {
    cats.forEachIndexed { index, cat ->
        if (index > 0) Spacer(Modifier.size(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CatAvatar(photoPath = avatars[cat.id], name = cat.name, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(cat.name, style = MaterialTheme.typography.titleMedium)
                if (cat.coatAndMarks.isNotBlank()) {
                    Text(cat.coatAndMarks, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val personality = (cat.personalityTags.map { it.label } + listOf(cat.personalityNote))
            .filter { it.isNotBlank() }
            .joinToString("、")
        InfoLine("性格", personality)
        InfoLine(
            "喂食",
            listOf(cat.foodType, cat.foodAmount.let { if (it.isBlank()) "" else "每次 $it" }, cat.mealsPerDay.let { if (it.isBlank()) "" else "每天 $it" })
                .filter { it.isNotBlank() }
                .joinToString("，"),
        )
        InfoLine("罐头 / 冻干", cat.wetFoodNote)
        InfoLine(
            "喂药",
            listOf(cat.medicineName, cat.medicineDose, cat.medicineMethod, cat.medicineTime)
                .filter { it.isNotBlank() }
                .joinToString("，"),
        )
        InfoLine("备注", cat.note)
    }
}

/** 上次上门的记录 */
@Composable
fun LastRecordCard(record: LastRecord, cats: List<Cat>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "上次上门：${com.ilcf.weilemao.util.TimeFormat.dateWithWeekday(record.date)}",
                style = MaterialTheme.typography.titleMedium,
            )
            cats.forEach { cat ->
                val status = record.statusByCat[cat.id]
                Text(
                    text = "${cat.name}：${StatusText.summary(status)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (StatusText.hasAbnormal(status)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(top = 4.dp),
                )
                status?.note?.takeIf { it.isNotBlank() }?.let {
                    Text("　备注：$it", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (record.note.isNotBlank()) {
                Text("总备注：${record.note}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/**
 * 一条检查项。整行可点；需拍照且还没勾的，点了打开相机（拍完自动勾上）。
 * 没完成的可以写原因：文字先存在本页面，每打一个字就写库。
 */
@Composable
fun ChecklistRow(
    item: VisitChecklistItem,
    onToggle: () -> Unit,
    onReasonChange: (String) -> Unit,
) {
    var reason by remember(item.id) { mutableStateOf(item.undoneReason) }
    var showReason by remember(item.id) { mutableStateOf(item.undoneReason.isNotBlank()) }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggle)
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = item.isDone, onCheckedChange = { onToggle() })
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (item.isDone) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                )
                if (item.requiresPhoto) {
                    Text(
                        text = if (item.isDone) "需拍照 · 已完成" else "需拍照 · 点这一行打开相机",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (!item.isDone && !showReason) {
                TextButton(onClick = { showReason = true }) { Text("没做？") }
            }
        }
        if (!item.isDone && showReason) {
            OutlinedTextField(
                value = reason,
                onValueChange = {
                    reason = it
                    onReasonChange(it)
                },
                label = { Text("没完成的原因") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, bottom = 8.dp),
            )
        }
    }
}

/** 一只猫的本次状态：每项一排大按钮，点一下选中，再点一下取消；异常选项选中时是红色 */
@Composable
fun CatStatusBlock(
    cat: Cat,
    avatarPath: String?,
    status: CatVisitStatus?,
    onChange: (CatVisitStatus.() -> CatVisitStatus) -> Unit,
) {
    var note by remember(cat.id) { mutableStateOf(status?.note.orEmpty()) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CatAvatar(photoPath = avatarPath, name = cat.name, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Text(cat.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (!StatusText.isFilled(status)) {
                    Text("还没填", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                }
            }
            StatusRow("见到", SeenStatus.entries, status?.seen, { it.label }, { it == SeenStatus.NOT_FOUND }) { v -> onChange { copy(seen = v) } }
            StatusRow("进食", EatingStatus.entries, status?.eating, { it.label }, { it.isAbnormal }) { v -> onChange { copy(eating = v) } }
            StatusRow("饮水", DrinkingStatus.entries, status?.drinking, { it.label }, { it.isAbnormal }) { v -> onChange { copy(drinking = v) } }
            StatusRow("排便", ToiletStatus.entries, status?.toilet, { it.label }, { it.isAbnormal }) { v -> onChange { copy(toilet = v) } }
            StatusRow("呕吐", VomitStatus.entries, status?.vomit, { it.label }, { it.isAbnormal }) { v -> onChange { copy(vomit = v) } }
            StatusRow("精神", SpiritStatus.entries, status?.spirit, { it.label }, { it.isAbnormal }) { v -> onChange { copy(spirit = v) } }
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it
                    onChange { copy(note = it) }
                },
                label = { Text("这只猫的备注（可选）") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun <T> StatusRow(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    isAbnormal: (T) -> Boolean,
    onSelect: (T?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            options.forEach { option ->
                val abnormal = isAbnormal(option)
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(if (option == selected) null else option) },
                    label = { Text(optionLabel(option)) },
                    colors = if (abnormal) {
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    } else {
                        FilterChipDefaults.filterChipColors()
                    },
                    modifier = Modifier.heightIn(min = 40.dp),
                )
            }
        }
    }
}

/** 照片缩略图，左下角标着是哪只猫 */
@Composable
fun VisitPhotoThumb(photo: Photo, catName: String?, onClick: () -> Unit) {
    val photoStorage = LocalAppContainer.current.photoStorage
    Box(
        Modifier
            .size(104.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = photoStorage.resolve(photo.filePath),
            contentDescription = "照片",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(104.dp),
        )
        if (catName != null) {
            Text(
                text = catName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
