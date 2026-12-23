package com.dsh.giteeview.feature.home

/** 内置编辑精选清单（Gitee 无公开热榜/探索 API，不爬官网，不伪造全站热榜）。 */
object FeaturedPicks {
    val topics: List<Pair<String, List<String>>> = listOf(
        "Java 与后端" to listOf(
            "dromara/hutool",
            "macrozheng/mall",
            "y_project/RuoYi",
            "dromara/sa-token",
            "dromara/RuoYi-Vue-Plus",
            "apache/dubbo",
        ),
        "云原生与运维" to listOf(
            "dromara/Jpom",
            "dromara/hertzbeat",
            "zhengqingya/docker-compose",
            "dromara/easy-es",
        ),
        "前端与 Web" to listOf(
            "layui/layui",
            "ElemeFE/element",
        ),
        "AI 与基础软件" to listOf(
            "PaddlePaddle/PaddleOCR",
            "mindspore/mindspore",
            "openharmony/docs",
            "openharmony/arkui_ace_engine",
            "LiteOS/LiteOS",
        ),
    )

    val allNames: List<String> = topics.flatMap { it.second }
}
