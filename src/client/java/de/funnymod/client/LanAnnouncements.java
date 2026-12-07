package de.funnymod.client;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;

public final class LanAnnouncements {
	private LanAnnouncements() {}

	/** Send the original vanilla announcement on each broadcast-capable LAN. */
	public static boolean sendOnLan(DatagramPacket ping) {
		boolean sent = false;
		try {
			var interfaces = NetworkInterface.getNetworkInterfaces();
			while (interfaces.hasMoreElements()) {
				var nic = interfaces.nextElement();
				if (!nic.isUp() || nic.isLoopback()) continue;
				for (var addr : nic.getInterfaceAddresses()) {
					if (!(addr.getAddress() instanceof Inet4Address) || addr.getBroadcast() == null) continue;
					try (var socket = new MulticastSocket(new InetSocketAddress(addr.getAddress(), 0))) {
						// Vanilla listens on wildcard UDP 4445, so it can also hear a subnet broadcast.
						socket.setBroadcast(true);
						socket.send(new DatagramPacket(ping.getData(), ping.getOffset(), ping.getLength(),
								addr.getBroadcast(), ping.getPort()));
						sent = true;
					} catch (IOException ignored) { /* Another interface or multicast may still work. */ }
					try (var socket = new MulticastSocket(new InetSocketAddress(addr.getAddress(), 0))) {
						socket.setNetworkInterface(nic);
						socket.setTimeToLive(1);
						socket.send(ping);
						sent = true;
					} catch (IOException ignored) { /* A disconnected adapter must not stop LAN discovery. */ }
				}
			}
		} catch (IOException ignored) { /* The vanilla send is still attempted. */ }
		return sent;
	}
}
