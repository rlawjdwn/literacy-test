package com.agentedu.fullnative.codex

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Android 시스템 DNS가 일부 Wi-Fi에서 auth.openai.com을 못 푸는 경우가 있어
 * 기본 DNS 실패 시 DNS-over-HTTPS로 한 번 더 조회합니다.
 */
object HttpClients {
    val default: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private object FallbackDns : Dns {
        private val doh: Dns by lazy {
            DnsOverHttps.Builder()
                .client(
                    OkHttpClient.Builder()
                        .connectTimeout(10, TimeUnit.SECONDS)
                        .readTimeout(10, TimeUnit.SECONDS)
                        .build()
                )
                .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(
                    InetAddress.getByName("1.1.1.1"),
                    InetAddress.getByName("1.0.0.1"),
                )
                .build()
        }

        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                Dns.SYSTEM.lookup(hostname)
            } catch (systemError: UnknownHostException) {
                try {
                    doh.lookup(hostname)
                } catch (dohError: UnknownHostException) {
                    throw UnknownHostException(
                        "$hostname DNS 조회 실패. 시스템 DNS: ${systemError.message}, DoH: ${dohError.message}"
                    )
                }
            }
        }
    }
}
