package com.shizq.bika.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
internal fun UnifiedNoticeScreen(
    onAccept: () -> Unit,
    onExit: () -> Unit,
) {
    BackHandler { onExit() }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(
                "使用须知",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 18.dp),
            )
            Text(
                "欢迎使用三原色。首次使用前请阅读以下内容。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                UnifiedNoticeBody()
                Spacer(Modifier.height(12.dp))
            }
            var checked by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { checked = it },
                )
                Text(
                    "我已年满 18 周岁，并已阅读上述内容",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 4.dp).weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onExit,
                    modifier = Modifier.weight(1f),
                ) { Text("退出应用") }
                Button(
                    onClick = onAccept,
                    enabled = checked,
                    modifier = Modifier.weight(1f),
                ) { Text("进入应用") }
            }
        }
    }
}

/**
 * Full notice body shared by the first-run gate and the read-only dialog in
 * Settings → 关于与开源声明.
 */
@Composable
internal fun UnifiedNoticeBody() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NoticeSection(
            title = "适龄提示",
            body = "本应用可访问的第三方来源包含成人向内容，仅限年满 18 周岁的用户使用；未成年人请立即退出。请在遵守所在地法律法规的前提下使用。",
        )
        NoticeSection(
            title = "非官方与内容来源",
            body = "本应用是非官方、非商业的个人项目，与 Bika、JMComic3、Pixiv、Pixiv Viewer、HibiAPI 及其维护者没有隶属、合作或背书关系。本应用不制作、不托管、不审核、不销售任何漫画、插画或小说内容；内容来自第三方站点，版权归其权利人。针对具体内容的版权投诉或删除请求，请联系实际托管内容的来源平台。",
        )
        NoticeSection(
            title = "账号与平台规则",
            body = "本应用是非官方客户端，可能不符合来源平台的服务条款。使用非官方客户端存在账号被限制、验证增强或封禁的风险，请自行评估；重要账号建议优先使用官方客户端。",
        )
        NoticeSection(
            title = "人机协作",
            body = "本应用由作者与 AI 编码工具（DeepSeek Harness）协作开发和维护，AI 会参与代码、测试、文档与部分素材制作。AI 可能出错，功能和来源可用性不保证；AI 参与开发不等于应用内内容由 AI 生成。DeepSeek 是开发工具，不是本应用的运营方、出资方或官方背书方。",
        )
        NoticeSection(
            title = "数据、备份与第三方服务",
            body = "本应用不运营自己的服务器；账号、收藏、历史等保存在本机，具体来源、API 节点、DNS 解析服务、GitHub 等仍会按其自身规则处理你的请求。备份文件可能包含私人历史、收藏、搜索记录与偏好，请妥善保管、不要公开分享；导入备份会覆盖本机对应数据（不含账号登录与已下载图片）。\n\n自动选线只在候选线路之间做可用性选择，不提供 VPN 或代理，不保证速度、可用性或匿名性；线路与节点可能由第三方提供。",
        )
        NoticeSection(
            title = "使用限制与安装来源",
            body = "请勿将本应用用于违法用途、向未成年人传播成人内容、绕过付费或 DRM、商业再分发或冒充官方；请遵守所在地法律和来源平台条款。下载内容仅限个人离线阅读，不代表获得授权，请勿再分发或上传。请只从项目 GitHub Releases 下载安装包并核对校验值；开发版可能改动或丢失数据，升级前请备份。",
        )
        NoticeSection(
            title = "责任边界",
            body = "本应用按现状提供，不保证可用性、准确性或安全性，也不保证适合特定用途。在适用法律允许的范围内，作者不对账号、设备、数据、流量或第三方内容造成的损失负责。来源平台的账号、内容和条款由其运营方负责。",
        )
    }
}

@Composable
private fun NoticeSection(title: String, body: String) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun UnifiedNoticeDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    "使用须知",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Box(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                    UnifiedNoticeBody()
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
            }
        }
    }
}
