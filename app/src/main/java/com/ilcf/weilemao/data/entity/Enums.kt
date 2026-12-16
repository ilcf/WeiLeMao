package com.ilcf.weilemao.data.entity

/*
 * 所有状态枚举集中放在这里。
 *
 * Room 存枚举时默认存它的"名字"（比如 "RECEIVED"），不是序号。
 * 所以以后可以随意调整枚举的先后顺序、加新值，老数据都不会错乱。
 * 但是【千万不要改已有值的名字】，改了老数据就认不出来了，只能改 label。
 *
 * label 是界面上显示的中文。
 */

/** 钥匙交接状态 */
enum class KeyStatus(val label: String) {
    NOT_HANDED_OVER("未交接"),
    RECEIVED("已收取"),
    RETURNED("已归还"),
}

/** 上门单状态 */
enum class VisitStatus(val label: String) {
    PENDING("待上门"),
    IN_PROGRESS("进行中"),
    COMPLETED("已完成"),
    CANCELLED("已取消"),
}

/** 猫咪性别 */
enum class CatGender(val label: String) {
    UNKNOWN("未知"),
    MALE("公"),
    FEMALE("母"),
}

/** 猫咪性格标签（可多选） */
enum class PersonalityTag(val label: String) {
    FRIENDLY("亲人"),
    SHY("怕生"),
    HIDES("会躲"),
    POUNCES("会扑人"),
    DASHES_OUT("会往外冲"),
}

/** 本次是否见到猫 */
enum class SeenStatus(val label: String) {
    SEEN("见到"),
    HIDING("躲着没出来"),
    NOT_FOUND("没找到"),
}

/** 进食情况 */
enum class EatingStatus(val label: String, val isAbnormal: Boolean) {
    ALL_EATEN("吃光", false),
    HALF_EATEN("吃了一半", false),
    BARELY_TOUCHED("几乎没动", true),
}

/** 饮水情况 */
enum class DrinkingStatus(val label: String, val isAbnormal: Boolean) {
    NORMAL("正常", false),
    LESS("偏少", true),
    NOT_NOTICED("没注意", false),
}

/** 排便排尿 */
enum class ToiletStatus(val label: String, val isAbnormal: Boolean) {
    NORMAL("正常", false),
    NONE("没有", true),
    DIARRHEA("腹泻", true),
    OTHER("其他", true),
}

/** 呕吐 */
enum class VomitStatus(val label: String, val isAbnormal: Boolean) {
    NONE("无", false),
    YES("有", true),
}

/** 精神状态 */
enum class SpiritStatus(val label: String, val isAbnormal: Boolean) {
    ACTIVE("活泼", false),
    NORMAL("正常", false),
    LETHARGIC("蔫", true),
}
