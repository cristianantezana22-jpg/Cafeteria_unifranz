import './soldout.css'

type SoldOutBadgeProps = {
  label: string
}

export function SoldOutBadge({ label }: SoldOutBadgeProps) {
  return <span className="soldout-badge" role="status">{label}</span>
}
