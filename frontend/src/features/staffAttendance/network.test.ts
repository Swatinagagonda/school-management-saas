import { describe, expect, it } from 'vitest'
import { isPrivateAddress } from './network'

describe('isPrivateAddress', () => {
  it('knows private, loopback and internal addresses', () => {
    for (const ip of ['10.0.0.5', '172.16.4.1', '172.31.255.1', '192.168.1.20', '127.0.0.1', '169.254.3.3',
      '100.64.0.1', '::1', 'fd12:3456::1', 'fe80::1', 'fe80::1%eth0', '::ffff:192.168.0.9',
      // How the server itself writes them: uncompressed.
      '0:0:0:0:0:0:0:1', '0:0:0:0:0:0:0:0', '0:0:0:0:0:ffff:c0a8:0009', 'FD00:0:0:0:0:0:0:1']) {
      expect(isPrivateAddress(ip), ip).toBe(true)
    }
  })

  it('treats public addresses as public', () => {
    for (const ip of ['103.21.4.7', '49.36.12.9', '172.32.0.1', '8.8.8.8', '2401:4900::1', '::ffff:103.21.4.7',
      '2401:4900:0:0:0:0:0:1', '0:0:0:0:0:ffff:6715:0407', 'not an address', '1:2:3']) {
      expect(isPrivateAddress(ip), ip).toBe(false)
    }
  })
})
