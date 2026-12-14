package com.yixiang.xiangqi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yixiang.xiangqi.AppController
import com.yixiang.xiangqi.R
import com.yixiang.xiangqi.engine.EngineStatus
import com.yixiang.xiangqi.ui.theme.YixiangKai
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun AboutScreen(controller: AppController, onBack: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val engineStatus by controller.engine.status.collectAsState()
    val engineState = when (val s = engineStatus) {
        is EngineStatus.Ready -> "就绪 · ${s.name}"
        is EngineStatus.Starting -> "正在加载引擎与权重…"
        is EngineStatus.Failed -> "启动失败：${s.message}"
        EngineStatus.Idle -> "尚未启动"
    }

    Scaffold(
        containerColor = scheme.surface,
        topBar = {
            SmallTopAppBar(
                title = stringResource(R.string.about),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = stringResource(R.string.back),
                            tint = scheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .scrollEndHaptic()
                .overScrollVertical()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 28.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "弈",
                        style = TextStyle(fontFamily = YixiangKai, fontSize = 36.sp),
                        color = scheme.primary,
                    )
                }
                Text(
                    text = "弈象",
                    style = MiuixTheme.textStyles.title3,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = "版本 1.0.0",
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                )
            }

            SmallTitle("引擎")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                insideMargin = PaddingValues(vertical = 4.dp),
            ) {
                BasicComponent(
                    title = "对弈引擎",
                    summary = "Pikafish 2026-09-06 · NNUE 神经网络评估 · C++",
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = scheme.dividerLine)
                BasicComponent(
                    title = "引擎状态",
                    summary = engineState,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = scheme.dividerLine)
                BasicComponent(
                    title = "许可协议",
                    summary = "应用与引擎：GPL-3.0 · 权重：NNUE License · 字体：SIL OFL 1.1",
                )
            }

            SmallTitle("致谢与来源")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                insideMargin = PaddingValues(16.dp),
            ) {
                Column {
                    Text(
                        text = "计算机象棋引擎 Pikafish 由开源社区维护，源自 Stockfish 架构。本应用把引擎与 NNUE 权重打包在安装包内，在本机离线运行，不发起网络请求。",
                        style = MiuixTheme.textStyles.body2,
                        color = scheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = "Pikafish 源代码与许可证：github.com/official-pikafish/Pikafish",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        text = "界面组件 Miuix 0.9.5-rc02（Apache-2.0）。内嵌显示字体是霞鹜文楷（SIL OFL 1.1）的子集，已按 OFL 要求更名为 Yixiang Kai Subset。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = "本应用的完整源代码（含构建脚本与签名配置说明）随发布仓库一并提供，遵循 GPL-3.0。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}
