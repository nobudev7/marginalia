import type { ArticleOpenMode } from '../../types';
import { OPEN_MODE_OPTIONS } from '../../utils/openMode';

interface OpenModeSelectorProps {
  value: ArticleOpenMode;
  onChange: (mode: ArticleOpenMode) => void;
  disabled?: boolean;
}

export function OpenModeSelector({ value, onChange, disabled }: OpenModeSelectorProps) {
  return (
    <div>
      <div
        className="grid grid-cols-4 rounded-xl border border-paper-300 overflow-hidden text-[11px] sm:text-xs font-medium"
        role="radiogroup"
        aria-label="When opening articles"
      >
        {OPEN_MODE_OPTIONS.map((opt) => (
          <button
            key={opt.value}
            type="button"
            role="radio"
            aria-checked={value === opt.value}
            disabled={disabled}
            onClick={() => onChange(opt.value)}
            className={`py-2 px-1 text-center transition-colors cursor-pointer disabled:opacity-50 ${
              value === opt.value
                ? 'bg-amberAccent-700 text-paper-50'
                : 'bg-paper-50 text-ink-600 hover:bg-paper-200/70'
            }`}
          >
            {opt.label}
          </button>
        ))}
      </div>
      <p className="mt-1.5 text-[11px] text-ink-500">
        {OPEN_MODE_OPTIONS.find((o) => o.value === value)?.hint}
      </p>
    </div>
  );
}
