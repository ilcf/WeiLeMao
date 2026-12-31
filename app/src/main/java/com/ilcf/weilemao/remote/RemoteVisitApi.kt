package com.ilcf.weilemao.remote

import com.ilcf.weilemao.data.VisitInput
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.ConflictDetector
import com.ilcf.weilemao.util.TimeFormat
import com.ilcf.weilemao.util.VisitSchedule
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * 电脑网页的上门单接口（第二批）。
 *
 * 建单、改单、取消、删除、批量排期全部走 [VisitRepository]，和手机上点按钮是同一套代码；
 * 批量排期的日期用 [VisitSchedule] 算，冲突用 [ConflictDetector] 判断，规则和手机完全一致。
 * 提醒（含一加的系统日历提醒）盯着数据库，这里改了它会自动跟着变，不用另外通知。
 *
 * 接口一览（都在 /api/ 下面）：
 * - GET  visits?from=2027-01-26&to=2027-03-08   一段日期内的单（含两头）
 * - GET  visits/{id}                              一张单的详情
 * - POST visits                                   新建或修改一张
 * - POST visits/{id}/cancel、visits/{id}/restore  取消、恢复
 * - DELETE visits/{id}                            彻底删除
 * - POST visits/schedule                          批量排期：算出时间点
 * - POST visits/conflicts                         检查时间冲突
 * - POST visits/batch                             批量排期：一次生成
 * - POST series/{seriesId}/cancel、series/{seriesId}/time   整批取消、整批改时间
 */
class RemoteVisitApi(
    private val visitRepository: VisitRepository,
    private val visitDao: VisitDao,
    private val statusDao: CatVisitStatusDao,
    private val clientDao: ClientDao,
    private val addressDao: AddressDao,
    private val catDao: CatDao,
    private val checklistDao: ChecklistDao,
) {

    suspend fun route(r: HttpRequest, seg: List<String>): HttpResponse = when {
        r.method == "GET" && seg == listOf("visits") -> okJson(
            ListSerializer(VisitItemDto.serializer()),
            list(parseDate(r.query["from"].orEmpty()), parseDate(r.query["to"].orEmpty())),
        )
        r.method == "POST" && seg == listOf("visits") ->
            okJson(IdDto.serializer(), IdDto(save(r.readJson(VisitInDto.serializer()))))
        r.method == "POST" && seg == listOf("visits", "schedule") ->
            okJson(ScheduleDto.serializer(), schedule(r.readJson(ScheduleInDto.serializer())))
        r.method == "POST" && seg == listOf("visits", "conflicts") ->
            okJson(ListSerializer(ConflictDto.serializer()), conflicts(r.readJson(ConflictCheckInDto.serializer())))
        r.method == "POST" && seg == listOf("visits", "batch") ->
            okJson(CountDto.serializer(), CountDto(batch(r.readJson(BatchInDto.serializer()))))

        r.method == "GET" && seg.size == 2 && seg[0] == "visits" ->
            okJson(VisitDetailDto.serializer(), detail(parseId(seg[1])))
        r.method == "POST" && seg.size == 3 && seg[0] == "visits" && seg[2] == "cancel" -> {
            cancel(parseId(seg[1]))
            okEmpty()
        }
        r.method == "POST" && seg.size == 3 && seg[0] == "visits" && seg[2] == "restore" -> {
            restore(parseId(seg[1]))
            okEmpty()
        }
        r.method == "DELETE" && seg.size == 2 && seg[0] == "visits" -> {
            visitDao.getById(parseId(seg[1])) ?: throw ApiException(404, NOT_FOUND)
            visitRepository.deleteVisit(parseId(seg[1]))
            okEmpty()
        }

        r.method == "POST" && seg.size == 3 && seg[0] == "series" && seg[2] == "cancel" ->
            okJson(CountDto.serializer(), CountDto(visitRepository.cancelSeries(existingSeries(seg[1]))))
        r.method == "POST" && seg.size == 3 && seg[0] == "series" && seg[2] == "time" -> {
            val body = r.readJson(SeriesTimeInDto.serializer())
            val count = visitRepository.changeSeriesTime(
                existingSeries(seg[1]),
                body.fromTime?.takeIf { it.isNotBlank() }?.let(::parseTime),
                parseTime(body.newTime),
            )
            okJson(CountDto.serializer(), CountDto(count))
        }

        else -> throw ApiException(404, "没有这个接口：${r.method} ${r.path}")
    }

    // —— 查 ——

    private suspend fun list(from: LocalDate, to: LocalDate): List<VisitItemDto> {
        if (to.isBefore(from)) throw ApiException(400, "结束日期不能早于开始日期")
        if (ChronoUnit.DAYS.between(from, to) > MAX_LIST_DAYS) throw ApiException(400, "一次最多查 $MAX_LIST_DAYS 天")
        val items = visitDao.observeListBetween(TimeFormat.startOfDay(from), TimeFormat.startOfDay(to.plusDays(1))).first()
        val conflictIds = ConflictDetector.conflictingIds(items.map { it.visit })
        val names = catNames(items.map { it.visit.id })
        return items.map { it.toDto(names[it.visit.id].orEmpty(), it.visit.id in conflictIds) }
    }

    private suspend fun detail(visitId: Long): VisitDetailDto {
        val item = visitDao.getListItem(visitId) ?: throw ApiException(404, NOT_FOUND)
        val visit = item.visit
        // 冲突只可能和前后一天内的单发生（时长最多 12 小时）
        val dayStart = TimeFormat.startOfDay(TimeFormat.toLocalDate(visit.plannedStart))
        val around = visitDao.observeBetween(dayStart - DAY_MILLIS, dayStart + 2 * DAY_MILLIS).first()
        val conflict = visitId in ConflictDetector.conflictingIds(around)
        val seriesPending = visit.seriesId?.let { visitDao.getPendingBySeries(it) }.orEmpty()
        return VisitDetailDto(
            visit = item.toDto(catNames(listOf(visitId))[visitId].orEmpty(), conflict),
            catIds = statusDao.getByVisit(visitId).map { it.catId },
            templateId = visit.templateId,
            templateName = visit.templateId?.let { checklistDao.getTemplateById(it)?.name },
            arrivedAt = visit.actualArrivalAt?.let(TimeFormat::short),
            departedAt = visit.actualDepartureAt?.let(TimeFormat::short),
            seriesPendingCount = seriesPending.size,
            seriesTimes = seriesPending.map { TimeFormat.time(it.plannedStart) }.distinct().sorted(),
        )
    }

    /** 每张单的猫名，"花花、大头"。分段查：SQLite 一次能带的参数个数有上限 */
    private suspend fun catNames(visitIds: List<Long>): Map<Long, String> =
        visitIds.chunked(900)
            .flatMap { statusDao.getCatNames(it) }
            .groupBy { it.visitId }
            .mapValues { (_, cats) -> cats.joinToString("、") { it.name } }

    // —— 建、改 ——

    private suspend fun save(input: VisitInDto): Long {
        val start = TimeFormat.toMillis(LocalDateTime.of(parseDate(input.date), parseTime(input.time)))
        val visitInput = validated(input.clientId, input.addressId, input.catIds, input.templateId, input.durationMinutes, input.note)
        if (input.id == 0L) return visitRepository.createVisit(visitInput, start)

        val existing = visitDao.getById(input.id) ?: throw ApiException(404, NOT_FOUND)
        if (existing.clientId != input.clientId) {
            throw ApiException(400, "改单不能换客户。要换客户，请删掉这张重新建")
        }
        if (!visitRepository.updatePendingVisit(input.id, visitInput, start)) {
            throw ApiException(409, "这张单已经开始、完成或取消了，不能再改")
        }
        return input.id
    }

    /** 检查客户、地址、猫、模板、时长都对得上，然后拼成 [VisitInput] */
    private suspend fun validated(
        clientId: Long,
        addressId: Long,
        catIds: List<Long>,
        templateId: Long?,
        durationMinutes: Int,
        note: String,
    ): VisitInput {
        clientDao.getById(clientId) ?: throw ApiException(400, "请选择客户（这个客户可能在手机上删掉了）")
        val address = addressDao.getById(addressId) ?: throw ApiException(400, "请选择地址")
        if (address.clientId != clientId) throw ApiException(400, "地址不属于这个客户")
        val distinctCats = catIds.distinct()
        val cats = if (distinctCats.isEmpty()) emptyList() else catDao.getByIds(distinctCats)
        if (cats.size != distinctCats.size || cats.any { it.clientId != clientId }) {
            throw ApiException(400, "勾选的猫不属于这个客户，刷新一下页面再试")
        }
        if (templateId != null && checklistDao.getTemplateById(templateId) == null) {
            throw ApiException(400, "这个检查清单模板已经不存在了，刷新一下页面再选")
        }
        if (durationMinutes !in MIN_DURATION..MAX_DURATION) {
            throw ApiException(400, "时长要在 $MIN_DURATION～$MAX_DURATION 分钟之间")
        }
        return VisitInput(
            clientId = clientId,
            addressId = addressId,
            catIds = distinctCats,
            templateId = templateId,
            durationMinutes = durationMinutes,
            note = note.take(MAX_NOTE),
        )
    }

    private suspend fun cancel(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: throw ApiException(404, NOT_FOUND)
        when (visit.status) {
            VisitStatus.COMPLETED -> throw ApiException(409, "已完成的单不能取消，不要了可以删除")
            VisitStatus.CANCELLED -> Unit
            else -> visitRepository.cancelVisit(visitId)
        }
    }

    private suspend fun restore(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: throw ApiException(404, NOT_FOUND)
        if (visit.status != VisitStatus.CANCELLED) throw ApiException(409, "只有已取消的单能恢复")
        visitRepository.restoreVisit(visitId)
    }

    // —— 批量排期 ——

    private fun schedule(input: ScheduleInDto): ScheduleDto {
        val start = parseDate(input.startDate)
        val end = parseDate(input.endDate)
        if (end.isBefore(start)) throw ApiException(400, "结束日期不能早于开始日期")
        if (input.everyNDays !in 1..MAX_EVERY_N_DAYS) throw ApiException(400, "频率要在每 1～$MAX_EVERY_N_DAYS 天一次之间")
        val times = input.times.map(::parseTime).distinct()
        if (times.isEmpty()) throw ApiException(400, "至少要有一个时间点")
        // 不截断的话会有多少个，用来告诉网页"超出上限了"
        val fullCount = (ChronoUnit.DAYS.between(start, end) / input.everyNDays + 1) * times.size
        val starts = VisitSchedule.generate(start, end, input.everyNDays, times)
        return ScheduleDto(
            starts = starts.map { it.toString() },
            limited = fullCount > starts.size,
            max = VisitSchedule.MAX_VISITS,
        )
    }

    private suspend fun batch(input: BatchInDto): Int {
        val starts = input.starts.map(::parseDateTime).distinct().sorted()
        if (starts.isEmpty()) throw ApiException(400, "没有要生成的单，检查一下日期范围和时间点")
        if (starts.size > VisitSchedule.MAX_VISITS) throw ApiException(400, "一次最多生成 ${VisitSchedule.MAX_VISITS} 张")
        val visitInput = validated(input.clientId, input.addressId, input.catIds, input.templateId, input.durationMinutes, input.note)
        return visitRepository.createVisits(
            input = visitInput,
            starts = starts.map(TimeFormat::toMillis),
            seriesId = UUID.randomUUID().toString(),
        ).size
    }

    /** 每个时间点和已有的单撞不撞。只返回撞了的 */
    private suspend fun conflicts(input: ConflictCheckInDto): List<ConflictDto> {
        if (input.durationMinutes !in MIN_DURATION..MAX_DURATION) return emptyList()
        val starts = input.starts.map(::parseDateTime).distinct().sorted()
        if (starts.isEmpty()) return emptyList()
        if (starts.size > VisitSchedule.MAX_VISITS) throw ApiException(400, "一次最多检查 ${VisitSchedule.MAX_VISITS} 个时间点")
        val from = TimeFormat.toMillis(starts.first()) - DAY_MILLIS
        val to = TimeFormat.toMillis(starts.last()) + DAY_MILLIS
        val existing = visitDao.observeListBetween(from, to).first()
        val clientNames = existing.associate { it.visit.id to it.clientName }
        val visits = existing.map { it.visit }
        return starts.mapNotNull { start ->
            val hits = ConflictDetector.overlapping(TimeFormat.toMillis(start), input.durationMinutes, visits, input.excludeId)
            if (hits.isEmpty()) {
                null
            } else {
                ConflictDto(
                    start = start.toString(),
                    with = hits.map { "${TimeFormat.timeRange(it.plannedStart, it.durationMinutes)} ${clientNames[it.id].orEmpty()}" },
                )
            }
        }
    }

    private suspend fun existingSeries(seriesId: String): String {
        if (visitDao.getBySeries(seriesId).isEmpty()) throw ApiException(404, "这一批单不存在了（可能在手机上删掉了）")
        return seriesId
    }

    // —— 小工具 ——

    private fun VisitListItem.toDto(catNames: String, conflict: Boolean) = VisitItemDto(
        id = visit.id,
        clientId = visit.clientId,
        clientName = clientName,
        addressId = visit.addressId,
        addressLabel = addressLabel,
        date = TimeFormat.toLocalDate(visit.plannedStart).toString(),
        time = TimeFormat.time(visit.plannedStart),
        endTime = TimeFormat.time(visit.plannedStart + visit.durationMinutes * 60_000L),
        durationMinutes = visit.durationMinutes,
        status = visit.status.name,
        statusLabel = visit.status.label,
        catNames = catNames,
        seriesId = visit.seriesId,
        note = visit.note,
        conflict = conflict,
    )

    private fun parseDate(text: String): LocalDate = try {
        LocalDate.parse(text.trim())
    } catch (e: Exception) {
        throw ApiException(400, "日期不对：$text")
    }

    private fun parseTime(text: String): LocalTime = try {
        LocalTime.parse(text.trim()).withSecond(0).withNano(0)
    } catch (e: Exception) {
        throw ApiException(400, "时间不对：$text")
    }

    private fun parseDateTime(text: String): LocalDateTime = try {
        LocalDateTime.parse(text.trim()).withSecond(0).withNano(0)
    } catch (e: Exception) {
        throw ApiException(400, "时间点不对：$text")
    }

    private companion object {
        const val NOT_FOUND = "这张单不存在了（可能在手机上删掉了）"
        const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        const val MAX_LIST_DAYS = 100L
        const val MIN_DURATION = 5
        const val MAX_DURATION = 720
        const val MAX_EVERY_N_DAYS = 30
        const val MAX_NOTE = 2000
    }
}
