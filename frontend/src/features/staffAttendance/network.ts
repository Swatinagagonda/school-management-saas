/**
 * Whether an address belongs to a private or internal network rather than the
 * public internet: 10.x, 172.16-31.x, 192.168.x, 127.x, 169.254.x, 100.64-127.x
 * (carrier-grade NAT), 0.x, and the IPv6 equivalents -- loopback, unique local
 * (fc00::/7), link-local (fe80::/10) and IPv4-mapped forms of the above.
 *
 * When the server sees one of these, it is the address of a proxy in front of
 * it, or of the school's own router when the server sits inside the school.
 * Allowing it in one click could let every scan through, so it is not offered.
 *
 * IPv6 is expanded before it is checked: the server writes loopback as
 * 0:0:0:0:0:0:0:1, not ::1.
 */
export function isPrivateAddress(address: string): boolean {
  const ip = address.trim().toLowerCase()
  const v4 = ipv4(ip)
  if (v4) return privateV4(v4)

  const groups = ipv6Groups(ip)
  if (!groups) return false
  // IPv4-mapped (::ffff:a.b.c.d): judge the IPv4 address inside.
  if (groups.slice(0, 5).every((g) => g === 0) && groups[5] === 0xffff) {
    return privateV4([groups[6]! >> 8, groups[6]! & 0xff, groups[7]! >> 8, groups[7]! & 0xff])
  }
  const unspecifiedOrLoopback = groups.slice(0, 7).every((g) => g === 0) && groups[7]! <= 1
  return unspecifiedOrLoopback || (groups[0]! & 0xfe00) === 0xfc00 || (groups[0]! & 0xffc0) === 0xfe80
}

function ipv4(text: string): number[] | null {
  const match = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(text)
  if (!match) return null
  const octets = match.slice(1).map(Number)
  return octets.every((o) => o <= 255) ? octets : null
}

function privateV4([a, b]: number[]): boolean {
  return a === 10 || a === 127 || a === 0
    || (a === 172 && b! >= 16 && b! <= 31)
    || (a === 192 && b === 168)
    || (a === 169 && b === 254)
    || (a === 100 && b! >= 64 && b! <= 127)
}

/** The eight 16-bit groups of an IPv6 address, any written form; null if it is not one. */
function ipv6Groups(text: string): number[] | null {
  let rest = text.replace(/%.*$/, '')   // a zone, as in fe80::1%eth0
  // A trailing IPv4 part (::ffff:192.168.0.9) becomes its two hex groups.
  const dotted = /(\d{1,3}(?:\.\d{1,3}){3})$/.exec(rest)
  if (dotted) {
    const v4 = ipv4(dotted[1]!)
    if (!v4) return null
    const hex = (n: number) => n.toString(16)
    rest = rest.slice(0, dotted.index) + `${hex((v4[0]! << 8) | v4[1]!)}:${hex((v4[2]! << 8) | v4[3]!)}`
  }
  const halves = rest.split('::')
  if (halves.length > 2) return null
  const parse = (part: string) => (part === '' ? [] : part.split(':'))
  const head = parse(halves[0]!)
  const back = halves.length === 2 ? parse(halves[1]!) : []
  if ([...head, ...back].some((g) => !/^[0-9a-f]{1,4}$/.test(g))) return null
  const known = head.length + back.length
  if (halves.length === 1 ? known !== 8 : known > 7) return null
  const zeros: number[] = halves.length === 2 ? new Array<number>(8 - known).fill(0) : []
  return [...head, ...zeros.map(String), ...back].map((g) => parseInt(g, 16))
}
