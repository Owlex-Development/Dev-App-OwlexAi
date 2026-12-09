package com.owlex.ai.linux

/**
 * A Linux distribution that can be installed: an official container image from Docker
 * Hub (the arm64 variant), unpacked and run with proot, as proot-distro does.
 */
data class Distro(
    val id: String,
    val name: String,
    val description: String,
    /** Docker Hub repository, e.g. "library/ubuntu". */
    val image: String,
    val tag: String,
    /** Rough download size, for the list. */
    val approxMb: Int,
    /** The package manager's install command, shown as a hint. */
    val installHint: String
)

object Distros {
    val all = listOf(
        Distro(
            "alpine", "Alpine Linux",
            "Tiny and fast. Uses apk and musl. The best start on a phone.",
            "library/alpine", "latest", 4, "apk add python3"
        ),
        Distro(
            "ubuntu", "Ubuntu 24.04 LTS",
            "The most popular Linux. Huge number of guides and packages, with apt.",
            "library/ubuntu", "24.04", 29, "apt update && apt install python3"
        ),
        Distro(
            "debian", "Debian",
            "Stable and well tested; the base of Ubuntu. Uses apt.",
            "library/debian", "stable-slim", 29, "apt update && apt install python3"
        ),
        Distro(
            "fedora", "Fedora",
            "Up-to-date packages from the Red Hat world. Uses dnf.",
            "library/fedora", "latest", 60, "dnf install python3"
        ),
        Distro(
            "kali", "Kali Linux",
            "Debian-based, made for security testing. Tools install with apt.",
            "kalilinux/kali-rolling", "latest", 55, "apt update && apt install nmap"
        ),
        Distro(
            "opensuse", "openSUSE Tumbleweed",
            "Rolling release with the newest software. Uses zypper.",
            "opensuse/tumbleweed", "latest", 45, "zypper install python3"
        ),
        Distro(
            "rocky", "Rocky Linux",
            "Enterprise Linux, compatible with Red Hat Enterprise Linux. Uses dnf.",
            "library/rockylinux", "9-minimal", 40, "microdnf install python3"
        )
    )

    fun byId(id: String?): Distro? = all.firstOrNull { it.id == id }
}
