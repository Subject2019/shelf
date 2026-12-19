package com.echoshelf.app.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import com.echoshelf.app.data.AuthStore

/**
 * 给 Media3 的流请求动态注入 Authorization 头。
 * 后端以 Bearer 鉴权（无独立 play-token 接口），每次创建数据源时读取最新 token。
 */
@OptIn(UnstableApi::class)
class BearerHttpDataSourceFactory(private val auth: AuthStore) : HttpDataSource.Factory {
    private val base = DefaultHttpDataSource.Factory()

    override fun createDataSource(): HttpDataSource {
        val token = auth.accessToken
        base.setDefaultRequestProperties(
            if (token.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $token"),
        )
        return base.createDataSource()
    }

    override fun setDefaultRequestProperties(
        defaultRequestProperties: Map<String, String>,
    ): HttpDataSource.Factory {
        base.setDefaultRequestProperties(defaultRequestProperties)
        return this
    }
}
