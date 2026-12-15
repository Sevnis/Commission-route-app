import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import QuoteForm from './QuoteForm';
import type { QuoteFormValues } from './types';
import type { FieldErrors, FieldName } from './validation';

interface RenderedForm {
  onChange: ReturnType<typeof vi.fn<(values: QuoteFormValues) => void>>;
  onSubmit: ReturnType<typeof vi.fn<() => void>>;
  registerField: ReturnType<typeof vi.fn<(name: FieldName, element: HTMLElement | null) => void>>;
}

const EMPTY_VALUES: QuoteFormValues = {
  applicationId: '',
  loanAmount: '',
  loanTermInMonths: '',
  riskBand: '',
};

function renderForm(
  overrides: Partial<{
    values: QuoteFormValues;
    errors: FieldErrors;
    busy: boolean;
  }> = {},
): RenderedForm {
  const onChange = vi.fn<(values: QuoteFormValues) => void>();
  const onSubmit = vi.fn<() => void>();
  const registerField = vi.fn<(name: FieldName, element: HTMLElement | null) => void>();
  render(
    <QuoteForm
      values={overrides.values ?? EMPTY_VALUES}
      errors={overrides.errors ?? {}}
      busy={overrides.busy ?? false}
      onChange={onChange}
      onSubmit={onSubmit}
      registerField={registerField}
    />,
  );
  return { onChange, onSubmit, registerField };
}

describe('QuoteForm', () => {
  it('renders all four labelled fields with controlled values', () => {
    renderForm({
      values: {
        applicationId: 'APP-1',
        loanAmount: '250000.00',
        loanTermInMonths: '72',
        riskBand: 'MEDIUM',
      },
    });
    expect(screen.getByLabelText('Application ID (optional)')).toHaveValue('APP-1');
    expect(screen.getByLabelText('Loan amount (AUD)')).toHaveValue('250000.00');
    expect(screen.getByLabelText('Loan term (months)')).toHaveValue('72');
    expect(screen.getByLabelText('Risk band')).toHaveValue('MEDIUM');
  });

  it('reports edits through onChange with merged values', async () => {
    const user = userEvent.setup();
    const { onChange } = renderForm();
    await user.type(screen.getByLabelText('Loan amount (AUD)'), '1234');
    // Controlled field: parent owns the value, so each keystroke reports
    // the single typed character against the unchanged prop value.
    expect(onChange).toHaveBeenCalledWith(expect.objectContaining({ loanAmount: '1' }));
    expect(onChange).toHaveBeenLastCalledWith(expect.objectContaining({ loanAmount: '4' }));
    await user.selectOptions(screen.getByLabelText('Risk band'), 'HIGH');
    expect(onChange).toHaveBeenLastCalledWith(expect.objectContaining({ riskBand: 'HIGH' }));
  });

  it('calls onSubmit when the generate button is clicked', async () => {
    const user = userEvent.setup();
    const { onSubmit } = renderForm();
    await user.click(screen.getByRole('button', { name: 'Generate Quote' }));
    expect(onSubmit).toHaveBeenCalledTimes(1);
  });

  it('disables the button and shows progress text while busy', () => {
    renderForm({ busy: true });
    const button = screen.getByRole('button', { name: 'Generating…' });
    expect(button).toBeDisabled();
  });

  it('shows field errors and wires aria-invalid/describedby to them', () => {
    renderForm({
      errors: {
        loanAmount: 'Enter an amount of 0 or more, with up to 2 decimal places.',
        riskBand: 'Select a risk band.',
      },
    });
    expect(
      screen.getByText('Enter an amount of 0 or more, with up to 2 decimal places.'),
    ).toBeInTheDocument();
    expect(screen.getByText('Select a risk band.')).toBeInTheDocument();
    const amount = screen.getByLabelText('Loan amount (AUD)');
    expect(amount).toHaveAttribute('aria-invalid', 'true');
    expect(amount).toHaveAttribute('aria-describedby', 'loanAmount-error');
    const band = screen.getByLabelText('Risk band');
    expect(band).toHaveAttribute('aria-invalid', 'true');
    expect(band).toHaveAttribute('aria-describedby', 'riskBand-error');
    expect(screen.getByLabelText('Loan term (months)')).toHaveAttribute('aria-invalid', 'false');
  });

  it('registers each field element for focus management', () => {
    const { registerField } = renderForm();
    expect(registerField).toHaveBeenCalledWith(
      'applicationId',
      screen.getByLabelText('Application ID (optional)'),
    );
    expect(registerField).toHaveBeenCalledWith(
      'loanAmount',
      screen.getByLabelText('Loan amount (AUD)'),
    );
    expect(registerField).toHaveBeenCalledWith('riskBand', screen.getByLabelText('Risk band'));
  });
});
