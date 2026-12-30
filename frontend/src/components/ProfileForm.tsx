import type { ProfileFields, Profile } from '../types/api';

type Key = keyof ProfileFields;
export type ProfileErrors = Partial<Record<Key, string>>;

/** Limits come from UpdateProfileDto. */
const FIELDS: {
  key: Key;
  label: string;
  max: number;
  auto: string;
  type?: string;
  wide?: boolean;
}[] = [
  { key: 'firstName', label: 'First name', max: 50, auto: 'given-name' },
  { key: 'lastName', label: 'Last name', max: 50, auto: 'family-name' },
  { key: 'email', label: 'Email', max: 200, auto: 'email', type: 'email' },
  { key: 'phone', label: 'Phone', max: 20, auto: 'tel', type: 'tel' },
  { key: 'address', label: 'Street and number', max: 200, auto: 'street-address', wide: true },
  { key: 'city', label: 'City', max: 50, auto: 'address-level2' },
  { key: 'state', label: 'State', max: 50, auto: 'address-level1' },
  { key: 'zip', label: 'ZIP or postal code', max: 20, auto: 'postal-code' },
];
const NEEDED: [Key, string][] = [
  ['address', 'Add a street and number.'],
  ['city', 'Add a city.'],
  ['state', 'Add a state.'],
  ['zip', 'Add a ZIP or postal code.'],
];
export const toFields = (profile: Profile): ProfileFields =>
  Object.fromEntries(
    FIELDS.map(({ key }) => [key, profile[key] ?? '']),
  ) as unknown as ProfileFields;
export const trimmed = (fields: ProfileFields): ProfileFields =>
  Object.fromEntries(
    Object.entries(fields).map(([k, v]) => [k, (v as string).trim()]),
  ) as unknown as ProfileFields;
export const sameProfile = (a: ProfileFields, b: ProfileFields) =>
  FIELDS.every(({ key }) => a[key] === b[key]);
export const nameOf = (p: Pick<Profile, 'firstName' | 'lastName'>) =>
  [p.firstName, p.lastName]
    .map((x) => x?.trim())
    .filter(Boolean)
    .join(' ');

export const checkProfile = (fields: ProfileFields, forDelivery: boolean): ProfileErrors => {
  const errors: ProfileErrors = {};
  const f = trimmed(fields);
  if (f.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(f.email))
    errors.email = 'That email looks incomplete.';
  if (forDelivery) for (const [key, message] of NEEDED) if (!f[key]) errors[key] = message;
  return errors;
};

export const ProfileFieldsets = ({
  value,
  errors,
  onChange,
  prefix,
}: {
  value: ProfileFields;
  errors: ProfileErrors;
  onChange: (next: ProfileFields, key: Key) => void;
  prefix: string;
}) => (
  <div className="fs">
    {FIELDS.map(({ key, label, max, auto, type = 'text', wide }) => (
      <label key={key} className={wide ? 'wide2' : ''}>
        {label}
        <input
          id={`${prefix}-${key}`}
          name={key}
          type={type}
          maxLength={max}
          autoComplete={auto}
          value={value[key]}
          aria-invalid={!!errors[key]}
          aria-describedby={errors[key] ? `${prefix}-e-${key}` : undefined}
          onChange={(e) => onChange({ ...value, [key]: e.target.value }, key)}
        />
        {errors[key] && (
          <small className="err" id={`${prefix}-e-${key}`}>
            {errors[key]}
          </small>
        )}
      </label>
    ))}
  </div>
);
