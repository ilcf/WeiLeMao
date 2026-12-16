package com.ilcf.weilemao.data

import androidx.room.TypeConverter
import com.ilcf.weilemao.data.entity.PersonalityTag

/**
 * 类型转换器：Room 只认识数字、字符串这类基础类型，
 * 别的类型要告诉它怎么存、怎么读回来。
 *
 * 单个枚举 Room 自己会处理（存名字），这里只处理"多选的性格标签"：
 * 存成 "FRIENDLY,SHY" 这样的逗号分隔字符串。
 */
class Converters {

    @TypeConverter
    fun personalityTagsToString(tags: Set<PersonalityTag>): String =
        tags.joinToString(separator = ",") { it.name }

    @TypeConverter
    fun stringToPersonalityTags(value: String): Set<PersonalityTag> {
        if (value.isBlank()) return emptySet()
        return value.split(",")
            .mapNotNull { name -> PersonalityTag.entries.firstOrNull { it.name == name } }
            .toSet()
    }
}
