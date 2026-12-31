package com.ilcf.weilemao.remote

import android.content.Context
import com.ilcf.weilemao.data.CatPhotoDraft
import com.ilcf.weilemao.data.DeleteResult
import com.ilcf.weilemao.data.ProfileRepository
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatGender
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.KeyStatus
import com.ilcf.weilemao.data.entity.PersonalityTag
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.PhotoStorage
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer

/** 网页请求出错：message 直接显示在网页上 */
class ApiException(val status: Int, override val message: String) : Exception(message)

/**
 * 电脑网页的"后台"：把请求翻译成对数据库的读写。
 *
 * 写操作全部走 [ProfileRepository]（和手机上的编辑页同一套代码），
 * 所以规则一致，手机上的页面也会因为数据库变化自动刷新。
 *
 * 第一批：客户、地址、猫（含猫咪照片）；第二批：上门单（在 [RemoteVisitApi]）。报告以后再加。
 */
class RemoteApi(
    private val context: Context,
    private val profileRepository: ProfileRepository,
    private val clientDao: ClientDao,
    private val addressDao: AddressDao,
    private val catDao: CatDao,
    private val checklistDao: ChecklistDao,
    private val photoStorage: PhotoStorage,
    private val settingsRepository: SettingsRepository,
    visitRepository: VisitRepository,
    visitDao: VisitDao,
    statusDao: CatVisitStatusDao,
) {
    /** 上门单相关的接口单独放一个文件，这里只负责转过去 */
    private val visitApi = RemoteVisitApi(
        visitRepository = visitRepository,
        visitDao = visitDao,
        statusDao = statusDao,
        clientDao = clientDao,
        addressDao = addressDao,
        catDao = catDao,
        checklistDao = checklistDao,
    )

    /**
     * 处理一次请求。
     * @param expectedHost 浏览器地址栏里应该是的"IP:端口"。不一致就拒绝（防止别的网站借你的浏览器来访问手机）
     */
    suspend fun handle(request: HttpRequest, expectedHost: String): HttpResponse {
        if (request.header("host") != expectedHost) {
            return HttpResponse.text("地址不对", 403)
        }
        return try {
            if (request.path.startsWith("/api/")) {
                // 改数据的请求必须带这个头：别的网站在你浏览器里偷偷发请求，带不了它（浏览器会拦）。
                // 读数据（GET）不要求：<img> 显示照片时带不了自定义头；别的网站也读不到返回的内容。
                if (request.method != "GET" && request.header("x-weilemao") != "1") {
                    throw ApiException(403, "请从喂了猫的管理页面操作")
                }
                api(request)
            } else {
                staticFile(request.path)
            }
        } catch (e: ApiException) {
            errorJson(e.status, e.message)
        }
    }

    // —— 网页文件（打包在 App 的 assets/web 里） ——

    private fun staticFile(path: String): HttpResponse {
        val name = when (path) {
            "/", "/index.html" -> "index.html"
            "/app.js" -> "app.js"
            "/app.css" -> "app.css"
            "/visits.js" -> "visits.js"
            else -> return HttpResponse.text("没有这个页面", 404)
        }
        val type = when {
            name.endsWith(".html") -> "text/html; charset=utf-8"
            name.endsWith(".js") -> "text/javascript; charset=utf-8"
            else -> "text/css; charset=utf-8"
        }
        val bytes = context.assets.open("web/$name").use { it.readBytes() }
        return HttpResponse(200, type, bytes)
    }

    // —— 数据接口 ——

    private suspend fun api(r: HttpRequest): HttpResponse {
        val seg = r.path.removePrefix("/api/").trimEnd('/').split("/")
        return when {
            r.method == "GET" && seg == listOf("meta") -> okJson(MetaDto.serializer(), meta())

            // 客户
            r.method == "GET" && seg == listOf("clients") -> okJson(
                ListSerializer(ClientListItemDto.serializer()),
                listClients(r.query["q"].orEmpty().trim(), r.query["archived"] == "1"),
            )
            r.method == "GET" && seg.size == 2 && seg[0] == "clients" ->
                okJson(ClientDetailDto.serializer(), clientDetail(parseId(seg[1])))
            r.method == "POST" && seg == listOf("clients") ->
                okJson(IdDto.serializer(), IdDto(saveClient(r.readJson(ClientDto.serializer()))))
            r.method == "POST" && seg.size == 3 && seg[0] == "clients" && seg[2] == "archive" -> {
                val body = r.readJson(ArchiveDto.serializer())
                profileRepository.setClientArchived(parseId(seg[1]), body.archived)
                okEmpty()
            }
            r.method == "DELETE" && seg.size == 2 && seg[0] == "clients" ->
                deleted(profileRepository.deleteClient(parseId(seg[1])))

            // 地址
            r.method == "POST" && seg == listOf("addresses") ->
                okJson(IdDto.serializer(), IdDto(saveAddress(r.readJson(AddressInDto.serializer()))))
            r.method == "DELETE" && seg.size == 2 && seg[0] == "addresses" ->
                deleted(profileRepository.deleteAddress(parseId(seg[1])))

            // 猫
            r.method == "POST" && seg == listOf("cats") ->
                okJson(IdDto.serializer(), IdDto(saveCat(r.readJson(CatDto.serializer()))))
            r.method == "DELETE" && seg.size == 2 && seg[0] == "cats" ->
                deleted(profileRepository.deleteCat(parseId(seg[1])))

            // 猫咪照片
            r.method == "POST" && seg.size == 3 && seg[0] == "cats" && seg[2] == "photos" ->
                okJson(IdDto.serializer(), IdDto(uploadCatPhoto(parseId(seg[1]), r.body)))
            r.method == "GET" && seg.size == 2 && seg[0] == "cat-photos" -> catPhoto(parseId(seg[1]))
            r.method == "DELETE" && seg.size == 2 && seg[0] == "cat-photos" -> {
                profileRepository.deleteCatPhoto(parseId(seg[1]))
                okEmpty()
            }
            r.method == "POST" && seg.size == 3 && seg[0] == "cat-photos" && seg[2] == "primary" -> {
                profileRepository.makeCatPhotoPrimary(parseId(seg[1]))
                okEmpty()
            }

            // 上门单
            seg[0] == "visits" || seg[0] == "series" -> visitApi.route(r, seg)

            else -> throw ApiException(404, "没有这个接口：${r.method} ${r.path}")
        }
    }

    private suspend fun meta() = MetaDto(
        appName = "喂了猫",
        keyStatuses = KeyStatus.entries.map { OptionDto(it.name, it.label) },
        genders = CatGender.entries.map { OptionDto(it.name, it.label) },
        personalityTags = PersonalityTag.entries.map { OptionDto(it.name, it.label) },
        templates = checklistDao.observeTemplates().first().map { TemplateOptionDto(it.id, it.name) },
        visitStatuses = VisitStatus.entries.map { OptionDto(it.name, it.label) },
        defaultDurationMinutes = settingsRepository.defaultVisitDuration(),
    )

    private suspend fun listClients(keyword: String, includeArchived: Boolean) =
        clientDao.observeListItems(keyword, includeArchived).first().map {
            ClientListItemDto(
                id = it.client.id,
                name = it.client.name,
                phone = it.client.phone,
                wechatNickname = it.client.wechatNickname,
                isArchived = it.client.isArchived,
                catNames = it.catNames.orEmpty(),
            )
        }

    private suspend fun clientDetail(clientId: Long): ClientDetailDto {
        val client = clientDao.getById(clientId) ?: throw ApiException(404, "客户不存在（可能在手机上删掉了）")
        val addresses = addressDao.getByClient(clientId)
        val cats = catDao.observeByClient(clientId).first()
        return ClientDetailDto(
            client = client.toDto(),
            addresses = addresses.map { it.toDto() },
            cats = cats.map { cat -> cat.toDto(catDao.getPhotos(cat.id).map { it.id }) },
        )
    }

    private suspend fun saveClient(input: ClientDto): Long {
        val name = input.name.trim()
        if (name.isEmpty()) throw ApiException(400, "请填写客户称呼")
        val base = if (input.id == 0L) {
            Client(name = name)
        } else {
            clientDao.getById(input.id) ?: throw ApiException(404, "客户不存在（可能在手机上删掉了）")
        }
        return profileRepository.saveClient(
            base.copy(
                name = name,
                phone = input.phone.trim(),
                wechatNickname = input.wechatNickname.trim(),
                note = input.note.trim(),
                emergencyContactName = input.emergencyContactName.trim(),
                emergencyContactPhone = input.emergencyContactPhone.trim(),
                defaultTemplateId = input.defaultTemplateId,
            ),
        )
    }

    private suspend fun saveAddress(input: AddressInDto): Long {
        val fullAddress = input.fullAddress.trim()
        if (fullAddress.isEmpty()) throw ApiException(400, "请填写完整地址")
        clientDao.getById(input.clientId) ?: throw ApiException(404, "客户不存在（可能在手机上删掉了）")
        val keyStatus = enumOr(input.keyStatus, KeyStatus.NOT_HANDED_OVER)
        val base = if (input.id == 0L) {
            Address(clientId = input.clientId)
        } else {
            val existing = addressDao.getById(input.id) ?: throw ApiException(404, "地址不存在（可能在手机上删掉了）")
            if (existing.clientId != input.clientId) throw ApiException(400, "地址不属于这个客户")
            existing
        }
        return profileRepository.saveAddress(
            base.copy(
                label = input.label.trim(),
                fullAddress = fullAddress,
                unitDetail = input.unitDetail.trim(),
                entryNotes = input.entryNotes.trim(),
                keyStatus = keyStatus,
                keyStorageNote = input.keyStorageNote.trim(),
                // 门锁密码：网页不传 = 保持原样；传空 = 清除；传了 = 改成新的
                doorCode = input.doorCode?.trim() ?: base.doorCode,
                homeNotes = input.homeNotes.trim(),
                // 坐标只能在手机上现场校准，网页不改
            ),
        )
    }

    private suspend fun saveCat(input: CatDto): Long {
        val name = input.name.trim()
        if (name.isEmpty()) throw ApiException(400, "请填写猫的名字")
        val address = addressDao.getById(input.addressId) ?: throw ApiException(400, "请选择这只猫住在哪个地址")
        if (address.clientId != input.clientId) throw ApiException(400, "地址不属于这个客户")
        val base = if (input.id == 0L) {
            Cat(clientId = input.clientId, addressId = input.addressId, name = name)
        } else {
            val existing = catDao.getById(input.id) ?: throw ApiException(404, "猫咪不存在（可能在手机上删掉了）")
            if (existing.clientId != input.clientId) throw ApiException(400, "猫咪不属于这个客户")
            existing
        }
        val cat = base.copy(
            addressId = input.addressId,
            name = name,
            breed = input.breed.trim(),
            coatAndMarks = input.coatAndMarks.trim(),
            gender = enumOr(input.gender, CatGender.UNKNOWN),
            ageText = input.ageText.trim(),
            isNeutered = input.isNeutered,
            personalityTags = input.personalityTags.mapNotNull { tag -> PersonalityTag.entries.firstOrNull { it.name == tag } }.toSet(),
            personalityNote = input.personalityNote.trim(),
            foodType = input.foodType.trim(),
            foodAmount = input.foodAmount.trim(),
            mealsPerDay = input.mealsPerDay.trim(),
            wetFoodNote = input.wetFoodNote.trim(),
            medicineName = input.medicineName.trim(),
            medicineDose = input.medicineDose.trim(),
            medicineMethod = input.medicineMethod.trim(),
            medicineTime = input.medicineTime.trim(),
            vetName = input.vetName.trim(),
            vetPhone = input.vetPhone.trim(),
            note = input.note.trim(),
            isActive = input.isActive,
        )
        // 照片不动：原样交回去（照片用单独的接口加、删）
        val photos = if (cat.id == 0L) emptyList() else catDao.getPhotos(cat.id)
        return profileRepository.saveCat(
            cat,
            photos.map { CatPhotoDraft(it.id, it.filePath) },
            photos,
        )
    }

    private suspend fun uploadCatPhoto(catId: Long, bytes: ByteArray): Long {
        catDao.getById(catId) ?: throw ApiException(404, "猫咪不存在（可能在手机上删掉了）")
        if (bytes.isEmpty()) throw ApiException(400, "没收到照片")
        val path = photoStorage.importCatPhotoBytes(bytes) ?: throw ApiException(400, "这个文件不是图片，或者图片读不出来")
        return profileRepository.addCatPhoto(catId, path)
    }

    private suspend fun catPhoto(photoId: Long): HttpResponse {
        val photo = catDao.getPhotoById(photoId) ?: throw ApiException(404, "照片不存在")
        val file = photoStorage.resolve(photo.filePath)
        if (!file.exists()) throw ApiException(404, "照片文件找不到了")
        return HttpResponse(200, "image/jpeg", file.readBytes())
    }

    // —— 小工具 ——

    private fun Client.toDto() = ClientDto(
        id = id,
        name = name,
        phone = phone,
        wechatNickname = wechatNickname,
        note = note,
        emergencyContactName = emergencyContactName,
        emergencyContactPhone = emergencyContactPhone,
        defaultTemplateId = defaultTemplateId,
        isArchived = isArchived,
    )

    private fun Address.toDto() = AddressDto(
        id = id,
        clientId = clientId,
        label = label,
        fullAddress = fullAddress,
        unitDetail = unitDetail,
        entryNotes = entryNotes,
        keyStatus = keyStatus.name,
        keyStorageNote = keyStorageNote,
        // 门锁密码不发给网页，只告诉有没有
        hasDoorCode = doorCode.isNotBlank(),
        homeNotes = homeNotes,
        hasCoordinates = latitude != null && longitude != null,
    )

    private fun Cat.toDto(photoIds: List<Long>) = CatDto(
        id = id,
        clientId = clientId,
        addressId = addressId,
        name = name,
        breed = breed,
        coatAndMarks = coatAndMarks,
        gender = gender.name,
        ageText = ageText,
        isNeutered = isNeutered,
        personalityTags = personalityTags.map { it.name },
        personalityNote = personalityNote,
        foodType = foodType,
        foodAmount = foodAmount,
        mealsPerDay = mealsPerDay,
        wetFoodNote = wetFoodNote,
        medicineName = medicineName,
        medicineDose = medicineDose,
        medicineMethod = medicineMethod,
        medicineTime = medicineTime,
        vetName = vetName,
        vetPhone = vetPhone,
        note = note,
        isActive = isActive,
        photoIds = photoIds,
    )

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun deleted(result: DeleteResult) = when (result) {
        DeleteResult.Deleted -> okEmpty()
        is DeleteResult.Blocked -> errorJson(409, result.reason)
    }
}
