/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.monitors;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import app.owlcms.data.config.ForwardingConnection;

/**
 * Resolves forwarding URLs to their target endpoints so two URLs that reach the same host/IP,
 * scheme, port, and path (for example {@code ws://localhost:8096/ws} and {@code ws://127.0.0.1:8096/ws})
 * can be recognized as duplicates.
 *
 * <p>All addresses of this machine (loopback and local network interfaces) match each other.
 * Non-public LAN addresses match by resolved IP. Public hostnames only match identical hostnames,
 * since unrelated hosted services may share a public reverse-proxy IP.
 */
public final class ForwardingEndpointResolver {

	@FunctionalInterface
	public interface HostAddressLookup {
		List<InetAddress> resolve(String host) throws UnknownHostException;
	}

	public record EndpointIdentity(
	        String scheme,
	        String host,
	        int port,
	        String path,
	        boolean local,
	        Set<String> privateIps) {

		public boolean sameEndpoint(EndpointIdentity other) {
			if (other == null) {
				return false;
			}
			if (!scheme.equals(other.scheme) || port != other.port || !path.equals(other.path)) {
				return false;
			}
			if (host.equals(other.host)) {
				return true;
			}
			if (local && other.local) {
				return true;
			}
			for (String ip : privateIps) {
				if (other.privateIps.contains(ip)) {
					return true;
				}
			}
			return false;
		}
	}

	private static final long CACHE_TTL_MILLIS = 30_000L;
	private static final HostAddressLookup DEFAULT_HOST_LOOKUP = host -> List.of(InetAddress.getAllByName(host));
	private static final Supplier<Set<InetAddress>> DEFAULT_LOCAL_ADDRESSES = ForwardingEndpointResolver::enumerateLocalAddresses;

	private static volatile HostAddressLookup hostLookup = DEFAULT_HOST_LOOKUP;
	private static volatile Supplier<Set<InetAddress>> localAddressesSupplier = DEFAULT_LOCAL_ADDRESSES;

	private static final Map<String, CachedHostAddresses> hostCache = new ConcurrentHashMap<>();
	private static volatile CachedLocalAddresses localAddressesCache;

	private record CachedHostAddresses(List<InetAddress> addresses, long expiresAtMillis) {
	}

	private record CachedLocalAddresses(Set<InetAddress> addresses, long expiresAtMillis) {
	}

	private ForwardingEndpointResolver() {
	}

	/** Test hook to replace DNS and local-interface discovery with deterministic fakes. */
	public static void setLookupForTests(HostAddressLookup lookup, Supplier<Set<InetAddress>> localSupplier) {
		hostLookup = lookup != null ? lookup : DEFAULT_HOST_LOOKUP;
		localAddressesSupplier = localSupplier != null ? localSupplier : DEFAULT_LOCAL_ADDRESSES;
		clearCaches();
	}

	public static void resetLookupForTests() {
		setLookupForTests(DEFAULT_HOST_LOOKUP, DEFAULT_LOCAL_ADDRESSES);
	}

	public static void clearCaches() {
		hostCache.clear();
		localAddressesCache = null;
	}

	public static EndpointIdentity resolve(String rawUrl) {
		if (rawUrl == null || rawUrl.isBlank()) {
			return null;
		}
		String normalized = rawUrl.trim().replaceFirst("/+$", "");
		URI uri;
		try {
			uri = URI.create(normalized);
		} catch (IllegalArgumentException e) {
			return null;
		}
		String scheme = uri.getScheme();
		String rawHost = uri.getHost();
		if (scheme == null || rawHost == null || rawHost.isBlank()) {
			return null;
		}
		scheme = scheme.toLowerCase(Locale.ROOT);
		int port = uri.getPort();
		if (port < 0) {
			port = defaultPort(scheme);
		}
		String host = stripIpv6Brackets(rawHost).toLowerCase(Locale.ROOT);
		String path = normalizePath(uri.getPath());

		if ("localhost".equals(host)) {
			return new EndpointIdentity(scheme, host, port, path, true, Set.of());
		}

		List<InetAddress> resolved = lookupHost(host);
		Set<InetAddress> localAddresses = getLocalAddresses();
		boolean isLocal = false;
		Set<String> privateIps = new HashSet<>();
		for (InetAddress address : resolved) {
			if (address.isLoopbackAddress() || localAddresses.contains(address)) {
				isLocal = true;
			} else if (isNonPublicAddress(address)) {
				privateIps.add(address.getHostAddress());
			}
		}
		return new EndpointIdentity(scheme, host, port, path, isLocal, Collections.unmodifiableSet(privateIps));
	}

	/**
	 * Evaluate active connections in top-to-bottom precedence order (environment connections first,
	 * then persisted connections). The first active entry for an endpoint wins; any later active
	 * entry resolving to the same endpoint is returned as a duplicate mapped to the winning URL.
	 */
	public static Map<Integer, String> findDuplicateActiveIndices(List<ForwardingConnection> connections) {
		Map<Integer, String> duplicates = new LinkedHashMap<>();
		if (connections == null || connections.size() < 2) {
			return duplicates;
		}
		record ActiveEntry(String url, EndpointIdentity identity) {
		}
		List<ActiveEntry> winners = new ArrayList<>();
		for (int i = 0; i < connections.size(); i++) {
			ForwardingConnection connection = connections.get(i);
			if (connection == null || !connection.isActive()) {
				continue;
			}
			String rawUrl = connection.getUrl();
			EndpointIdentity identity = resolve(rawUrl);
			if (identity == null) {
				continue;
			}
			String normalizedUrl = rawUrl.trim().replaceFirst("/+$", "");
			String winningUrl = null;
			for (ActiveEntry winner : winners) {
				if (winner.identity().sameEndpoint(identity)) {
					winningUrl = winner.url();
					break;
				}
			}
			if (winningUrl != null) {
				duplicates.put(i, winningUrl);
			} else {
				winners.add(new ActiveEntry(normalizedUrl, identity));
			}
		}
		return duplicates;
	}

	private static int defaultPort(String scheme) {
		return switch (scheme) {
			case "http", "ws" -> 80;
			case "https", "wss" -> 443;
			default -> -1;
		};
	}

	private static String stripIpv6Brackets(String host) {
		if (host.startsWith("[") && host.endsWith("]")) {
			return host.substring(1, host.length() - 1);
		}
		return host;
	}

	private static String normalizePath(String path) {
		if (path == null || path.isEmpty() || "/".equals(path)) {
			return "";
		}
		return path.replaceFirst("/+$", "");
	}

	private static List<InetAddress> lookupHost(String host) {
		long now = System.currentTimeMillis();
		CachedHostAddresses cached = hostCache.get(host);
		if (cached != null && cached.expiresAtMillis() > now) {
			return cached.addresses();
		}
		List<InetAddress> resolved;
		try {
			resolved = hostLookup.resolve(host);
			if (resolved == null) {
				resolved = List.of();
			}
		} catch (UnknownHostException e) {
			resolved = List.of();
		}
		hostCache.put(host, new CachedHostAddresses(resolved, now + CACHE_TTL_MILLIS));
		return resolved;
	}

	private static Set<InetAddress> getLocalAddresses() {
		long now = System.currentTimeMillis();
		CachedLocalAddresses cached = localAddressesCache;
		if (cached != null && cached.expiresAtMillis() > now) {
			return cached.addresses();
		}
		Set<InetAddress> addresses = localAddressesSupplier.get();
		if (addresses == null) {
			addresses = Set.of();
		}
		localAddressesCache = new CachedLocalAddresses(addresses, now + CACHE_TTL_MILLIS);
		return addresses;
	}

	private static Set<InetAddress> enumerateLocalAddresses() {
		Set<InetAddress> addresses = new HashSet<>();
		try {
			Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
			while (interfaces != null && interfaces.hasMoreElements()) {
				NetworkInterface iface = interfaces.nextElement();
				Enumeration<InetAddress> ifaceAddresses = iface.getInetAddresses();
				while (ifaceAddresses.hasMoreElements()) {
					addresses.add(ifaceAddresses.nextElement());
				}
			}
		} catch (SocketException e) {
			// Best-effort; loopback check still works.
		}
		return Collections.unmodifiableSet(addresses);
	}

	private static boolean isNonPublicAddress(InetAddress address) {
		if (address.isSiteLocalAddress() || address.isLinkLocalAddress()) {
			return true;
		}
		byte[] bytes = address.getAddress();
		if (bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc) {
			// IPv6 Unique Local Address (fc00::/7)
			return true;
		}
		if (bytes.length == 4 && (bytes[0] & 0xff) == 100 && (bytes[1] & 0xc0) == 64) {
			// Shared Address Space / CGNAT (100.64.0.0/10, e.g. Tailscale)
			return true;
		}
		return false;
	}
}
