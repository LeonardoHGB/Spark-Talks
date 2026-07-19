package org.jivesoftware.spark.filetransfer;

import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;
import org.jivesoftware.smack.SmackConfiguration;
import org.jivesoftware.spark.util.log.Log;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.concurrent.TimeUnit;

public class HttpDownloader {

    private static final long MAX_FILE_SIZE = 1_048_576; // 1MB in bytes

    public static byte[] downloadContent(URI uri) {
        Log.debug("Start downloading " + uri.toString());
        if (isDisallowedTarget(uri)) {
            Log.warning("Refusing to auto-fetch image from a non-public or non-HTTP(S) address: " + uri);
            return null;
        }
        try (final CloseableHttpClient httpClient =
                 HttpClients.custom().useSystemProperties()
                     .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(SmackConfiguration.getDefaultReplyTimeout() / 10, TimeUnit.MILLISECONDS).build())
                     .build()
        ) {
            // First, make a pre-flight HEAD request to check the file size.
            // This also helps avoid calls to unsecure API that use GET method (e.g. routers cgi-bin scripts)
            final ClassicHttpRequest headRequest = ClassicRequestBuilder.head(uri)
                .setHeader("Accept", "image/*")
                .setHeader("User-Agent", "Spark HttpFileUpload")
                .build();

            Boolean sizeCheck = httpClient.execute(headRequest, response -> {
                if (response.getCode() != 200) {
                    // ok, that image is probably removed (404), forbidden (403), or this wasn't an image link but an API.
                    return false;
                }
                // Check the Content-Length
                Header contentLengthHeader = response.getFirstHeader("Content-Length");
                if (contentLengthHeader == null) {
                    return false;
                }
                long contentLength = Long.parseLong(contentLengthHeader.getValue());
                if (contentLength > MAX_FILE_SIZE || contentLength <= 0) {
                    Log.debug("File size " + contentLength + " bytes exceeds maximum limit of " + MAX_FILE_SIZE + " bytes for " + uri);
                    return false;
                }
                return true;
            });

            if (!sizeCheck) {
                Log.debug("File size check failed for " + uri);
                return null;
            }

            // Proceed with the GET request to download the file
            final ClassicHttpRequest request = ClassicRequestBuilder.get(uri)
                .setHeader("Accept", "image/*")
                .setHeader("User-Agent", "Spark HttpFileUpload")
                .build();

            byte[] contentBytes = httpClient.execute(request, response -> {
                if (response.getCode() != 200 || response.getEntity() == null) {
                    return null;
                }
                // double-check for the content length
                long contentLength = response.getEntity().getContentLength();
                if (contentLength > MAX_FILE_SIZE || contentLength <= 0) {
                    Log.debug("File size " + contentLength + " bytes exceeds maximum limit of " + MAX_FILE_SIZE + " bytes for " + uri);
                    return null;
                }
                byte[] content;
                try {
                    // First, read the content fully to avoid broken images
                    content = EntityUtils.toByteArray(response.getEntity());
                    return content;
                } catch (IOException e) {
                    Log.warning("Network error while loading picture from " + uri, e);
                    return null;
                } finally {
                    // if the connection is "prematurely closed," clean up the local resources
                    EntityUtils.consumeQuietly(response.getEntity());
                }
            });
            return contentBytes;
        } catch (Exception e) {
            Log.warning("Unable to download content from " + uri + ": " + e);
            return null;
        }
    }

    /**
     * Blocks auto-fetching of URLs that use a non-HTTP(S) scheme or resolve to a non-public address:
     * loopback, "any-local", link-local (which includes the {@code 169.254.169.254} cloud-metadata
     * endpoint), private/site-local, IPv6 unique-local, or multicast. This stops a peer-sent image link
     * from turning the client into an SSRF probe against internal services or a tracking pixel.
     *
     * <p>Residual: DNS rebinding between this check and the actual request is not covered — a public
     * hostname that re-resolves to a private IP could still slip through.
     */
    private static boolean isDisallowedTarget(URI uri) {
        final String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            return true;
        }
        final String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            return true;
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isLoopbackAddress() || address.isAnyLocalAddress()
                        || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                        || address.isMulticastAddress() || isUniqueLocalIpv6(address)) {
                    return true;
                }
            }
        } catch (UnknownHostException e) {
            return true;
        }
        return false;
    }

    /** IPv6 Unique Local Address range fc00::/7, which {@link InetAddress#isSiteLocalAddress()} does not cover. */
    private static boolean isUniqueLocalIpv6(InetAddress address) {
        if (address instanceof Inet6Address) {
            byte[] bytes = address.getAddress();
            return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
        }
        return false;
    }
}
