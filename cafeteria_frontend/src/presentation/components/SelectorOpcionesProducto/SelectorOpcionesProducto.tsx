import type { ProductOption } from '../../../domain/models'

type ProductOptionsPickerProps = {
  options: ProductOption[]
  selectedOptionIds: number[]
  onChange: (selectedOptionIds: number[]) => void
}

export function ProductOptionsPicker({
  options,
  selectedOptionIds,
  onChange,
}: ProductOptionsPickerProps) {
  const groups = Array.from(
    options.reduce((result, option) => {
      const current = result.get(option.group) ?? []
      current.push(option)
      result.set(option.group, current)
      return result
    }, new Map<string, ProductOption[]>()),
  )

  function selectRequiredOption(group: string, optionId: number) {
    onChange([
      ...selectedOptionIds.filter((selectedId) => {
        const selected = options.find((option) => option.id === selectedId)
        return selected?.group !== group
      }),
      optionId,
    ])
  }

  function toggleOptionalOption(optionId: number, checked: boolean) {
    onChange(checked
      ? [...selectedOptionIds, optionId]
      : selectedOptionIds.filter((selectedId) => selectedId !== optionId))
  }

  if (groups.length === 0) return null

  return (
    <div className="product-options-picker">
      {groups.map(([group, groupOptions]) => {
        const isRequired = groupOptions.some((option) => option.required)
        const label = group === 'variedad'
          ? 'Elige una variedad'
          : group === 'extras'
            ? 'Extras'
            : group

        return isRequired ? (
          <label className="product-option-select" key={group}>
            <span>{label}</span>
            <select
              value={selectedOptionIds.find((selectedId) =>
                groupOptions.some((option) => option.id === selectedId),
              ) ?? ''}
              onChange={(event) => selectRequiredOption(group, Number(event.target.value))}
              required
            >
              <option value="" disabled>Selecciona una opción</option>
              {groupOptions.map((option) => (
                <option key={option.id} value={option.id}>
                  {option.name}
                </option>
              ))}
            </select>
          </label>
        ) : (
          <fieldset className="product-option-extras" key={group}>
            <legend>{label}</legend>
            {groupOptions.map((option) => (
              <label key={option.id}>
                <input
                  type="checkbox"
                  checked={selectedOptionIds.includes(option.id)}
                  onChange={(event) => toggleOptionalOption(option.id, event.target.checked)}
                />
                <span>{option.name} (+Bs {option.additionalPrice.toFixed(2)})</span>
              </label>
            ))}
          </fieldset>
        )
      })}
    </div>
  )
}
