package com.telecon.gcheck.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.telecon.gcheck.core.AndroidEnvDetector
import com.telecon.gcheck.core.ControllerClient
import com.telecon.gcheck.core.Parsers
import com.telecon.gcheck.core.ProbeEngine
import com.telecon.gcheck.model.AndroidNetworkEnv
import com.telecon.gcheck.model.CheckOptions
import com.telecon.gcheck.model.CheckReport
import com.telecon.gcheck.model.EnvCheckReport
import com.telecon.gcheck.model.LocalPortHit
import com.telecon.gcheck.model.MainTab
import com.telecon.gcheck.model.PolicyGroup
import com.telecon.gcheck.model.ProbeStatus
import com.telecon.gcheck.model.ResultFilter
import com.telecon.gcheck.model.ResultViewMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class MainUiState(
    val activeTab: MainTab = MainTab.SINGLE,
    val networkEnv: AndroidNetworkEnv? = null,
    val discoverLoading: Boolean = false,

    // 通用环境检测
    val envLoading: Boolean = false,
    val envReport: EnvCheckReport? = null,
    val envError: String? = null,

    // 模式 1：综合体检
    val proxyInput: String = "",
    val discoveredPorts: List<LocalPortHit> = emptyList(),
    val optYoutube: Boolean = true,
    val optGemini: Boolean = true,
    val optClaude: Boolean = true,
    val optChatgpt: Boolean = true,
    val optIpQuality: Boolean = true,
    val optDeepPage: Boolean = true,
    val optSamples: Int = 3,
    val singleRunning: Boolean = false,
    val watchActive: Boolean = false,
    val watchStatus: String = "监听中：切节点后自动体检…",

    // 模式 2：分组遍历
    val ctrlType: String = "auto",
    val ctrlBase: String = "http://127.0.0.1:9090",
    val ctrlSecret: String = "",
    val mixedPort: String = "",
    val groups: List<PolicyGroup> = emptyList(),
    val selectedGroup: String = "",
    val alsoLeak: Boolean = true,
    val leakGroup: String = "",
    val sweepSamples: Int = 1,
    val swClaude: Boolean = true,
    val swChatgpt: Boolean = true,
    val swYoutube: Boolean = false,
    val swGemini: Boolean = false,
    val sweepRunning: Boolean = false,
    val sweepProgress: Float = 0f,
    val sweepHint: String = "点击「探测接口」或「读取分组」加载策略组（支持本机或局域网 Clash / Surge）。",

    // 模式 3：批量代理
    val batchInput: String = "",
    val btClaude: Boolean = true,
    val btChatgpt: Boolean = true,
    val btYoutube: Boolean = false,
    val btGemini: Boolean = false,
    val batchRunning: Boolean = false,
    val batchProgress: Float = 0f,
    val batchHint: String = "",

    // 结果展示区
    val results: List<CheckReport> = emptyList(),
    val resultFilter: ResultFilter = ResultFilter.ALL,
    val resultViewMode: ResultViewMode = ResultViewMode.CARD,
    val toastMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var watchJob: Job? = null
    private var sweepJob: Job? = null
    private var batchJob: Job? = null

    init {
        refreshNetworkEnv()
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun toast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun refreshNetworkEnv() {
        viewModelScope.launch {
            _uiState.update { it.copy(discoverLoading = true) }
            val env = AndroidEnvDetector.inspect(getApplication())
            _uiState.update { state ->
                state.copy(
                    networkEnv = env,
                    discoveredPorts = env.localPorts,
                    discoverLoading = false,
                    ctrlBase = if (state.ctrlBase == "http://127.0.0.1:9090" && env.controller != null) {
                        env.controller.base
                    } else state.ctrlBase
                )
            }
        }
    }

    fun discoverPorts() {
        viewModelScope.launch {
            val ports = AndroidEnvDetector.scanLocalProxyPorts()
            _uiState.update { it.copy(discoveredPorts = ports) }
            if (ports.isEmpty()) {
                toast("未发现常见本地代理端口（若已开 VPN/TUN，代理留空直测即可）")
            } else {
                toast("发现 ${ports.size} 个本地代理端口，点击标签即可填入")
            }
        }
    }

    fun updateProxyInput(v: String) = _uiState.update { it.copy(proxyInput = v) }
    fun toggleYoutube(v: Boolean) = _uiState.update { it.copy(optYoutube = v) }
    fun toggleGemini(v: Boolean) = _uiState.update { it.copy(optGemini = v) }
    fun toggleClaude(v: Boolean) = _uiState.update { it.copy(optClaude = v) }
    fun toggleChatgpt(v: Boolean) = _uiState.update { it.copy(optChatgpt = v) }
    fun toggleIpQuality(v: Boolean) = _uiState.update { it.copy(optIpQuality = v) }
    fun toggleDeepPage(v: Boolean) = _uiState.update { it.copy(optDeepPage = v) }
    fun updateSamples(v: Int) = _uiState.update { it.copy(optSamples = v.coerceIn(1, 5)) }

    /* ------------------------------------------------ 通用环境与泄漏体检 */

    fun runEnvCheck() {
        if (_uiState.value.envLoading) return
        val rawProxy = _uiState.value.proxyInput.trim()
        val parsed = if (rawProxy.isNotEmpty()) Parsers.parseProxyUri(rawProxy) else null
        if (rawProxy.isNotEmpty() && parsed == null) {
            toast("代理格式不正确，应如 http://127.0.0.1:7890")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(envLoading = true, envError = null) }
            try {
                val report = ProbeEngine.checkEnvLeaks(parsed?.normalizedUrl)
                _uiState.update { it.copy(envLoading = false, envReport = report) }
            } catch (e: Exception) {
                _uiState.update { it.copy(envLoading = false, envError = e.message ?: "环境体检失败") }
            }
        }
    }

    /* ------------------------------------------------ 模式 1：单代理/当前链路综合体检 */

    fun runSingleCheck(labelOverride: String = "") {
        if (_uiState.value.singleRunning) return
        val s = _uiState.value
        val rawProxy = s.proxyInput.trim()
        val parsed = if (rawProxy.isNotEmpty()) Parsers.parseProxyUri(rawProxy) else null
        if (rawProxy.isNotEmpty() && parsed == null) {
            toast("代理格式不正确，应如 http://127.0.0.1:7890")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(singleRunning = true) }
            try {
                val report = ProbeEngine.checkOne(
                    proxy = parsed?.normalizedUrl,
                    opts = CheckOptions(
                        samples = s.optSamples,
                        gemini = s.optGemini,
                        youtube = s.optYoutube,
                        claude = s.optClaude,
                        chatgpt = s.optChatgpt,
                        deepPage = s.optDeepPage,
                        ipQuality = s.optIpQuality,
                        label = labelOverride.ifBlank {
                            parsed?.normalizedUrl ?: if (s.networkEnv?.vpnActive == true) "当前 VPN/TUN" else "当前系统链路"
                        }
                    )
                )
                _uiState.update { state ->
                    state.copy(
                        singleRunning = false,
                        results = listOf(report) + state.results
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(singleRunning = false) }
                toast("体检失败：${e.message}")
            }
        }
    }

    /* ------------------------------------------------ Watch Mode 监听切节点自动测 */

    fun toggleWatchMode() {
        if (_uiState.value.watchActive) {
            stopWatchMode()
            return
        }
        val rawProxy = _uiState.value.proxyInput.trim()
        val parsed = if (rawProxy.isNotEmpty()) Parsers.parseProxyUri(rawProxy) else null
        if (rawProxy.isNotEmpty() && parsed == null) {
            toast("代理格式不正确，无法开启监听")
            return
        }
        _uiState.update {
            it.copy(
                watchActive = true,
                resultViewMode = ResultViewMode.MATRIX,
                watchStatus = "监听中：正在获取基准出口 IP…"
            )
        }
        watchJob = viewModelScope.launch {
            var lastIp: String? = null
            var round = 0
            while (isActive) {
                val peek = ProbeEngine.probeIp(parsed?.normalizedUrl, timeoutSec = 8)
                val ip = peek.ip
                if (!ip.isNullOrBlank() && ip != lastIp) {
                    round++
                    val prev = lastIp
                    lastIp = ip
                    val locTag = listOf(peek.country, peek.city).filter { it.isNotBlank() }.joinToString("/")
                    _uiState.update {
                        it.copy(
                            watchStatus = if (prev == null) {
                                "基准出口 $ip ($locTag)，正在首轮体检…"
                            } else {
                                "检测到切节点：$ip ($locTag)，自动体检中…"
                            }
                        )
                    }
                    val s = _uiState.value
                    val report = ProbeEngine.checkOne(
                        proxy = parsed?.normalizedUrl,
                        opts = CheckOptions(
                            samples = s.optSamples,
                            gemini = s.optGemini,
                            youtube = s.optYoutube,
                            claude = s.optClaude,
                            chatgpt = s.optChatgpt,
                            deepPage = s.optDeepPage,
                            ipQuality = s.optIpQuality,
                            label = "#$round ${locTag.ifBlank { ip }}"
                        )
                    )
                    _uiState.update { state ->
                        state.copy(
                            results = listOf(report) + state.results,
                            watchStatus = "已记录 #$round ($ip · ${peek.country.ifBlank { "?" }})，切换节点后自动再测…"
                        )
                    }
                } else if (ip.isNullOrBlank()) {
                    _uiState.update { it.copy(watchStatus = "等待网络连通（每 3 秒自动探测）…") }
                }
                delay(3000)
            }
        }
    }

    fun stopWatchMode() {
        watchJob?.cancel()
        watchJob = null
        _uiState.update { it.copy(watchActive = false, watchStatus = "已停止监听") }
    }

    /* ------------------------------------------------ 模式 2：策略组遍历 */

    fun updateCtrlType(v: String) = _uiState.update { it.copy(ctrlType = v) }
    fun updateCtrlBase(v: String) = _uiState.update { it.copy(ctrlBase = v, ctrlType = "auto") }
    fun updateCtrlSecret(v: String) = _uiState.update { it.copy(ctrlSecret = v) }
    fun updateMixedPort(v: String) = _uiState.update { it.copy(mixedPort = v) }
    fun selectGroup(v: String) = _uiState.update { it.copy(selectedGroup = v) }
    fun toggleAlsoLeak(v: Boolean) = _uiState.update { it.copy(alsoLeak = v) }
    fun selectLeakGroup(v: String) = _uiState.update { it.copy(leakGroup = v) }
    fun updateSweepSamples(v: Int) = _uiState.update { it.copy(sweepSamples = v.coerceIn(1, 5)) }
    fun toggleSwClaude(v: Boolean) = _uiState.update { it.copy(swClaude = v) }
    fun toggleSwChatgpt(v: Boolean) = _uiState.update { it.copy(swChatgpt = v) }
    fun toggleSwYoutube(v: Boolean) = _uiState.update { it.copy(swYoutube = v) }
    fun toggleSwGemini(v: Boolean) = _uiState.update { it.copy(swGemini = v) }

    fun autoDetectController() {
        viewModelScope.launch {
            _uiState.update { it.copy(sweepHint = "正在扫描常见本机 Clash / Surge 控制端口…") }
            val hit = ControllerClient.findController(_uiState.value.ctrlSecret.trim())
            if (hit != null) {
                if (hit.requiresAuth) {
                    _uiState.update {
                        it.copy(
                            ctrlType = hit.type,
                            ctrlBase = hit.base,
                            sweepHint = "已探测到 ${hit.type.uppercase()} 控制接口：${hit.base}，请先填入密钥（Secret / X-Key）再点击「读取分组」"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            ctrlType = hit.type,
                            ctrlBase = hit.base,
                            sweepHint = "已探测到 ${hit.type.uppercase()} 控制接口：${hit.base} (${hit.version})"
                        )
                    }
                    loadGroups()
                }
            } else {
                _uiState.update {
                    it.copy(
                        sweepHint = "未在本机发现控制端口。若用 Clash Meta / FlClash / sing-box，请在覆写中开启 external-controller: 127.0.0.1:9090，或填入局域网控制地址"
                    )
                }
            }
        }
    }

    fun loadGroups() {
        val s = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(sweepHint = "正在读取策略组…") }
            try {
                val res = ControllerClient.listGroups(s.ctrlBase.trim(), s.ctrlSecret.trim(), s.ctrlType)
                val selectableGroups = res.groups.filter { it.selectable }
                val candidates = selectableGroups.ifEmpty { res.groups }
                val firstGroup = candidates.firstOrNull { g ->
                    Regex("google|ai|节点|proxy|select|手动", RegexOption.IGNORE_CASE).containsMatchIn(g.name)
                }?.name ?: candidates.firstOrNull()?.name.orEmpty()

                val cfgPort = res.configs?.mixedPort ?: res.configs?.port
                val ctrlHost = Parsers.cleanControllerUrl(s.ctrlBase.trim())?.let { java.net.URI(it).host } ?: "127.0.0.1"
                val portReachable = if (cfgPort != null) {
                    ControllerClient.isPortReachable(ctrlHost, cfgPort)
                } else false
                val effectivePort = if (portReachable) cfgPort.toString() else ""

                val portHint = when {
                    portReachable -> " · 混合端口 :$cfgPort 可用"
                    cfgPort != null -> " · 端口 :$cfgPort 未开放，将直接走当前 VPN/TUN"
                    else -> " · 未配置混合端口，将直接走当前 VPN/TUN"
                }

                _uiState.update { state ->
                    state.copy(
                        ctrlType = res.type,
                        groups = res.groups,
                        selectedGroup = if (state.selectedGroup in res.groups.map { it.name }) state.selectedGroup else firstGroup,
                        leakGroup = res.leakGuess.orEmpty(),
                        mixedPort = effectivePort,
                        sweepHint = "读取成功：共 ${res.groups.size} 个策略组（${selectableGroups.size} 个可手切）$portHint"
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(sweepHint = "读取失败：${e.message}") }
            }
        }
    }

    fun startOrStopSweep() {
        if (_uiState.value.sweepRunning) {
            sweepJob?.cancel()
            return
        }
        val s = _uiState.value
        val target = s.groups.firstOrNull { it.name == s.selectedGroup }
        if (target == null) {
            toast("请先读取并选择一个策略组")
            return
        }
        if (!target.selectable) {
            toast("「${target.name}」是 ${target.type} 自动分组，不支持手动切换，请改选 Selector 手动选择组")
            return
        }
        val nodes = target.all.filterNot {
            Regex("^(DIRECT|REJECT|REJECT-DROP|PASS)$", RegexOption.IGNORE_CASE).matches(it)
        }
        if (nodes.isEmpty()) {
            toast("该策略组下没有可测节点")
            return
        }

        val leakObj = if (s.alsoLeak && s.leakGroup.isNotBlank() && s.leakGroup != target.name) {
            s.groups.firstOrNull { it.name == s.leakGroup && it.selectable }
        } else null
        val leakOrig = leakObj?.now?.takeIf { it.isNotBlank() }
        val origNode = target.now
        val base = s.ctrlBase.trim()
        val secret = s.ctrlSecret.trim()
        val type = if (s.ctrlType == "auto") "clash" else s.ctrlType
        val portNum = s.mixedPort.trim().toIntOrNull()
        val ctrlHost = Parsers.cleanControllerUrl(base)?.let { java.net.URI(it).host } ?: "127.0.0.1"

        _uiState.update {
            it.copy(
                sweepRunning = true,
                sweepProgress = 0f,
                resultViewMode = ResultViewMode.MATRIX,
                sweepHint = "准备遍历「${target.name}」，共 ${nodes.size} 个节点…"
            )
        }

        sweepJob = viewModelScope.launch {
            try {
                // 若用户填了混合端口，先核验连通性；本机不可达时自动回退当前 VPN/TUN
                val proxyUrl = if (portNum != null && portNum in 1..65535) {
                    if (ControllerClient.isPortReachable(ctrlHost, portNum)) {
                        "http://$ctrlHost:$portNum"
                    } else {
                        _uiState.update {
                            it.copy(sweepHint = "端口 $ctrlHost:$portNum 不可达，已自动回退走当前 VPN/TUN 通道…")
                        }
                        ""
                    }
                } else ""

                for ((idx, node) in nodes.withIndex()) {
                    _uiState.update {
                        it.copy(
                            sweepProgress = idx.toFloat() / nodes.size,
                            sweepHint = "正在测 [${idx + 1}/${nodes.size}] $node"
                        )
                    }
                    try {
                        ControllerClient.switchNode(base, target.name, node, secret, type)
                    } catch (e: Exception) {
                        _uiState.update { it.copy(sweepHint = "跳过 $node：${e.message}") }
                        continue
                    }
                    var leakOk: Boolean? = if (s.alsoLeak) false else null
                    if (s.alsoLeak && leakObj != null && leakOrig != null) {
                        leakOk = try {
                            ControllerClient.switchNode(base, leakObj.name, node, secret, type)
                            true
                        } catch (_: Exception) {
                            false
                        }
                    } else if (s.alsoLeak && s.leakGroup == target.name) {
                        leakOk = true
                    }

                    delay(1200)
                    val report = ProbeEngine.checkOne(
                        proxy = proxyUrl,
                        opts = CheckOptions(
                            samples = s.sweepSamples,
                            gemini = s.swGemini,
                            youtube = s.swYoutube,
                            claude = s.swClaude,
                            chatgpt = s.swChatgpt,
                            deepPage = false,
                            ipQuality = false,
                            label = node
                        )
                    ).copy(exitMeasured = leakOk)

                    _uiState.update { state ->
                        state.copy(
                            results = state.results + report,
                            sweepProgress = (idx + 1).toFloat() / nodes.size
                        )
                    }
                }
                _uiState.update { it.copy(sweepHint = "遍历完成，正在自动还原原节点…") }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(sweepHint = "已中止遍历，正在自动还原原节点…") }
            } finally {
                withContext(NonCancellable) {
                    if (origNode.isNotBlank()) {
                        runCatching { ControllerClient.switchNode(base, target.name, origNode, secret, type) }
                    }
                    if (leakObj != null && !leakOrig.isNullOrBlank()) {
                        runCatching { ControllerClient.switchNode(base, leakObj.name, leakOrig, secret, type) }
                    }
                }
                _uiState.update {
                    it.copy(
                        sweepRunning = false,
                        sweepHint = "已还原原节点${if (origNode.isNotBlank()) "：$origNode" else ""}"
                    )
                }
            }
        }
    }

    /* ------------------------------------------------ 模式 3：批量代理 */

    fun updateBatchInput(v: String) = _uiState.update { it.copy(batchInput = v) }
    fun toggleBtClaude(v: Boolean) = _uiState.update { it.copy(btClaude = v) }
    fun toggleBtChatgpt(v: Boolean) = _uiState.update { it.copy(btChatgpt = v) }
    fun toggleBtYoutube(v: Boolean) = _uiState.update { it.copy(btYoutube = v) }
    fun toggleBtGemini(v: Boolean) = _uiState.update { it.copy(btGemini = v) }

    fun startOrStopBatch() {
        if (_uiState.value.batchRunning) {
            batchJob?.cancel()
            return
        }
        val s = _uiState.value
        val lines = s.batchInput.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(100).toList()
        val valid = lines.mapNotNull { Parsers.parseProxyUri(it)?.normalizedUrl }
        if (valid.isEmpty()) {
            toast("请输入至少一条有效代理地址（如 http://127.0.0.1:7890）")
            return
        }
        val skipped = lines.size - valid.size
        _uiState.update {
            it.copy(
                batchRunning = true,
                batchProgress = 0f,
                resultViewMode = ResultViewMode.MATRIX,
                batchHint = "准备检测 ${valid.size} 个代理${if (skipped > 0) "（已忽略 $skipped 行无效格式）" else ""}"
            )
        }
        batchJob = viewModelScope.launch {
            try {
                for ((idx, proxy) in valid.withIndex()) {
                    _uiState.update {
                        it.copy(
                            batchProgress = idx.toFloat() / valid.size,
                            batchHint = "正在测 [${idx + 1}/${valid.size}] $proxy"
                        )
                    }
                    val report = ProbeEngine.checkOne(
                        proxy = proxy,
                        opts = CheckOptions(
                            samples = 1,
                            gemini = s.btGemini,
                            youtube = s.btYoutube,
                            claude = s.btClaude,
                            chatgpt = s.btChatgpt,
                            deepPage = false,
                            ipQuality = false,
                            label = proxy
                        )
                    )
                    _uiState.update { state ->
                        state.copy(
                            results = state.results + report,
                            batchProgress = (idx + 1).toFloat() / valid.size
                        )
                    }
                }
                _uiState.update { it.copy(batchHint = "批量检测完成，共 ${valid.size} 条") }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(batchHint = "已中止批量检测") }
            } finally {
                _uiState.update { it.copy(batchRunning = false) }
            }
        }
    }

    /* ------------------------------------------------ 结果管理与导出 */

    fun setResultFilter(filter: ResultFilter) = _uiState.update { it.copy(resultFilter = filter) }
    fun setResultViewMode(mode: ResultViewMode) = _uiState.update { it.copy(resultViewMode = mode) }
    fun clearResults() = _uiState.update { it.copy(results = emptyList()) }

    fun useDiscoveredPort(portHit: LocalPortHit) {
        _uiState.update {
            it.copy(
                proxyInput = portHit.proxyUrl,
                activeTab = MainTab.SINGLE
            )
        }
        toast("已填入 ${portHit.proxyUrl}")
    }

    fun jumpToControllerSweep() {
        val hit = _uiState.value.networkEnv?.controller ?: return
        _uiState.update {
            it.copy(
                ctrlType = hit.type,
                ctrlBase = hit.base,
                activeTab = MainTab.SWEEP,
                sweepHint = if (hit.requiresAuth) {
                    "已填入 ${hit.base}，请先输入密钥（Secret / X-Key）再点击「读取分组」"
                } else {
                    it.sweepHint
                }
            )
        }
        if (!hit.requiresAuth) {
            loadGroups()
        }
    }

    fun buildCsv(): String {
        val header = "节点/代理,综合等级,出口IP,IP地区,Google视角,YouTube_GL,Gemini,Claude,ChatGPT,分流分析,耗时(s),结论"
        fun esc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        val rows = _uiState.value.results.map { r ->
            listOf(
                r.label,
                r.level.name,
                r.ip.ip.orEmpty(),
                r.ipCountry,
                r.googleSay,
                if (r.youtube.skipped) "-" else (r.youtube.gl ?: r.youtube.status.name),
                if (r.gemini.skipped) "-" else "${r.gemini.status.name}(${r.gemini.code})",
                if (r.claude.skipped) "-" else "${r.claude.loc ?: "?"}(${r.claude.status.name})",
                if (r.chatgpt.skipped) "-" else "${r.chatgpt.loc ?: "?"}(${r.chatgpt.status.name})",
                if (r.split.checked) r.split.verdict else "-",
                String.format(Locale.US, "%.2f", r.elapsedSec),
                r.verdict
            ).joinToString(",") { esc(it) }
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    override fun onCleared() {
        watchJob?.cancel()
        sweepJob?.cancel()
        batchJob?.cancel()
        super.onCleared()
    }
}
