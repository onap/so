package org.onap.aaiclient.client;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Priority;
import javax.cache.Cache;
import javax.cache.CacheManager;
import javax.cache.Caching;
import javax.cache.configuration.Factory;
import javax.cache.configuration.FactoryBuilder;
import javax.cache.configuration.MutableCacheEntryListenerConfiguration;
import javax.cache.configuration.MutableConfiguration;
import javax.cache.expiry.ExpiryPolicy;
import javax.cache.integration.CacheLoader;
import javax.cache.integration.CacheWriter;
import javax.cache.spi.CachingProvider;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;
import jakarta.ws.rs.client.ClientResponseContext;
import jakarta.ws.rs.client.ClientResponseFilter;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Feature;
import jakarta.ws.rs.core.FeatureContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.ReaderInterceptor;
import jakarta.ws.rs.ext.ReaderInterceptorContext;


@Provider
public class CacheControlFeature implements Feature, Closeable {
    static final String NO_CACHE_PROPERTY = "no_client_cache";
    static final String CACHE_KEY_PROPERTY = "org.onap.aaiclient.client.cache.key";
    static final String SERVED_FROM_CACHE_PROPERTY = "org.onap.aaiclient.client.cache.served";

    private CachingProvider provider;
    private CacheManager manager;
    private Cache<CacheKey, CachedResponse> cache;
    private Factory<ExpiryPolicy> expiryPolicy;

    @Override
    public boolean configure(final FeatureContext context) {
        final Cache<CacheKey, CachedResponse> entryCache = createCache(context.getConfiguration().getProperties());
        context.register(new ServeFromCache(entryCache));
        context.register(new SkipNonOkResponses());
        context.register(new StoreOnRead(entryCache));
        return true;
    }

    static CacheKey keyOf(ClientRequestContext request) {
        return new CacheKey(request.getUri(), request.getHeaderString(HttpHeaders.ACCEPT));
    }

    @PreDestroy // TODO: check it is called
    public void close() {
        for (final Closeable c : Arrays.asList(cache, manager, provider)) {
            try {
                if (c != null) {
                    c.close();
                }
            } catch (final Exception e) {
                // no-op
            }
        }
    }

    private Cache<CacheKey, CachedResponse> createCache(final Map<String, Object> properties) {
        final Properties props = new Properties();
        props.putAll(properties);

        final String prefix = this.getClass().getName() + ".";
        final String uri = props.getProperty(prefix + "config-uri");
        final String name = props.getProperty(prefix + "name", this.getClass().getName());

        final ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();

        provider = Caching.getCachingProvider();
        try {
            synchronized (contextClassLoader) {
                manager = provider.getCacheManager(uri == null ? provider.getDefaultURI() : new URI(uri),
                        contextClassLoader, props);
                if (manager.getCache(name) == null) {
                    final MutableConfiguration<CacheKey, CachedResponse> configuration =
                            new MutableConfiguration<CacheKey, CachedResponse>()
                                    .setReadThrough(
                                            "true".equalsIgnoreCase(props.getProperty(prefix + "readThrough", "false")))
                                    .setWriteThrough("true"
                                            .equalsIgnoreCase(props.getProperty(prefix + "writeThrough", "false")))
                                    .setManagementEnabled("true"
                                            .equalsIgnoreCase(props.getProperty(prefix + "managementEnabled", "false")))
                                    .setStatisticsEnabled("true"
                                            .equalsIgnoreCase(props.getProperty(prefix + "statisticsEnabled", "false")))
                                    .setStoreByValue("true"
                                            .equalsIgnoreCase(props.getProperty(prefix + "storeByValue", "false")));

                    final String loader = props.getProperty(prefix + "loaderFactory");
                    if (loader != null) {
                        @SuppressWarnings("unchecked")
                        Factory<? extends CacheLoader<CacheKey, CachedResponse>> f =
                                newInstance(contextClassLoader, loader, Factory.class);
                        configuration.setCacheLoaderFactory(f);
                    }
                    final String writer = props.getProperty(prefix + "writerFactory");
                    if (writer != null) {
                        @SuppressWarnings("unchecked")
                        Factory<? extends CacheWriter<CacheKey, CachedResponse>> f =
                                newInstance(contextClassLoader, writer, Factory.class);
                        configuration.setCacheWriterFactory(f);
                    }
                    if (expiryPolicy != null) {

                        configuration.setExpiryPolicyFactory(expiryPolicy);
                    }
                    configuration.addCacheEntryListenerConfiguration(new MutableCacheEntryListenerConfiguration(
                            FactoryBuilder.factoryOf(new CacheLogger()), null, true, true));

                    cache = manager.createCache(name, configuration);
                } else {
                    cache = manager.getCache(name);
                }
                return cache;
            }
        } catch (final URISyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T newInstance(final ClassLoader contextClassLoader, final String clazz, final Class<T> cast) {
        try {
            return (T) contextClassLoader.loadClass(clazz).newInstance();
        } catch (final Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    public void setExpiryPolicyFactory(Factory<ExpiryPolicy> f) {
        this.expiryPolicy = f;
    }

    @Priority(Priorities.USER - 1)
    private static class ServeFromCache implements ClientRequestFilter {
        private final Cache<CacheKey, CachedResponse> cache;

        ServeFromCache(Cache<CacheKey, CachedResponse> cache) {
            this.cache = cache;
        }

        @Override
        public void filter(ClientRequestContext request) {
            if (!HttpMethod.GET.equals(request.getMethod())) {
                request.setProperty(NO_CACHE_PROPERTY, "true");
                return;
            }
            final CacheKey key = keyOf(request);
            request.setProperty(CACHE_KEY_PROPERTY, key);
            final CachedResponse hit = cache.get(key);
            if (hit == null) {
                return;
            }
            if (hit.isOutDated(System.currentTimeMillis())) {
                cache.remove(key, hit);
                return;
            }
            Response.ResponseBuilder ok = Response.ok(new ByteArrayInputStream(hit.getBody()));
            hit.getHeaders().forEach((name, values) -> values.forEach(value -> ok.header(name, value)));
            request.setProperty(SERVED_FROM_CACHE_PROPERTY, "true");
            request.abortWith(ok.build());
        }
    }

    private static class SkipNonOkResponses implements ClientResponseFilter {

        @Override
        public void filter(ClientRequestContext request, ClientResponseContext response) {
            if (response.getStatus() != Response.Status.OK.getStatusCode()) {
                request.setProperty(NO_CACHE_PROPERTY, "true");
            }
        }
    }

    private static class StoreOnRead implements ReaderInterceptor {
        private final Cache<CacheKey, CachedResponse> cache;

        StoreOnRead(Cache<CacheKey, CachedResponse> cache) {
            this.cache = cache;
        }

        @Override
        public Object aroundReadFrom(ReaderInterceptorContext context) throws IOException {
            final CacheKey key = (CacheKey) context.getProperty(CACHE_KEY_PROPERTY);
            if (key == null || context.getProperty(NO_CACHE_PROPERTY) != null
                    || context.getProperty(SERVED_FROM_CACHE_PROPERTY) != null) {
                return context.proceed();
            }
            final String cacheControlHeader = context.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL);
            if (cacheControlHeader == null) {
                return context.proceed();
            }
            final CacheControl cacheControl = CacheControl.valueOf(cacheControlHeader);
            if (cacheControl.isNoCache() || cacheControl.isNoStore() || cacheControl.getMaxAge() < 0) {
                return context.proceed();
            }
            final byte[] body = context.getInputStream().readAllBytes();
            context.setInputStream(new ByteArrayInputStream(body));
            final Object entity = context.proceed();
            final Map<String, List<String>> headers = new HashMap<>();
            context.getHeaders().forEach((name, values) -> headers.put(name, new ArrayList<>(values)));
            cache.put(key, new CachedResponse(headers, body, System.currentTimeMillis(), cacheControl.getMaxAge()));
            return entity;
        }
    }
}
