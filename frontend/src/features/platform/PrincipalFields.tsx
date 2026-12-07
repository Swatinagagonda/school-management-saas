import type { NewPrincipal } from '@/api/endpoints/platform'
import { Input } from '@/components/ui/Input'
import { fieldStyles } from '@/components/ui/fieldStyles'

/**
 * The principal's details (owner, 2026-12-07): name, gender and phone for their staff record, and the sign-in email
 * and password the provider gives them. They change the password at their first sign-in.
 */
export function PrincipalFields({ value, onChange }: { value: NewPrincipal; onChange: (next: NewPrincipal) => void }) {
  const set = (patch: Partial<NewPrincipal>) => onChange({ ...value, ...patch })
  return (
    <div className="grid gap-4 sm:grid-cols-2">
      <Input label="Principal's first name" required value={value.firstName} onChange={(e) => set({ firstName: e.target.value })} />
      <Input label="Last name" required value={value.lastName} onChange={(e) => set({ lastName: e.target.value })} />
      <div>
        <label htmlFor="principal-gender" className="mb-1.5 block text-sm font-medium text-ink-700">Gender</label>
        <select id="principal-gender" className={fieldStyles} value={value.gender}
          onChange={(e) => set({ gender: e.target.value as NewPrincipal['gender'] })}>
          <option value="FEMALE">Female</option>
          <option value="MALE">Male</option>
          <option value="OTHER">Other</option>
        </select>
      </div>
      <Input label="Phone" required inputMode="tel" placeholder="+91 98450 00000" value={value.phone}
        onChange={(e) => set({ phone: e.target.value })} />
      <Input label="Sign-in email" required type="email" autoComplete="off" value={value.email}
        onChange={(e) => set({ email: e.target.value })} />
      <Input label="Password" required type="password" autoComplete="new-password" hint="At least 10 characters; they change it at first sign-in"
        value={value.password} onChange={(e) => set({ password: e.target.value })} />
    </div>
  )
}
