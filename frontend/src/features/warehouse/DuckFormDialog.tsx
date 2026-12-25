import { zodResolver } from '@hookform/resolvers/zod';
import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Stack,
  TextField,
} from '@mui/material';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { ApiError } from '../../api/client';
import { COLORS, SIZES, type Duck } from '../../api/ducks';
import { duckSchema, type DuckFormValues } from './duckSchema';
import { useIdempotencyKey } from './useIdempotencyKey';

interface DuckFormDialogProps {
  /** The duck being edited; omit to add a new one. */
  duck?: Duck;
  onSubmit: (values: DuckFormValues, idempotencyKey: string) => Promise<void>;
  onClose: () => void;
}

/**
 * The single form for adding and editing. When editing, color and size are read-only. The parent
 * mounts it only while open, so every opening starts from fresh values.
 */
export function DuckFormDialog({ duck, onSubmit, onClose }: DuckFormDialogProps) {
  const editing = duck !== undefined;
  const [failure, setFailure] = useState<string>();
  const keyFor = useIdempotencyKey();
  const { control, handleSubmit, setError, formState } = useForm<DuckFormValues>({
    resolver: zodResolver(duckSchema(editing ? 'edit' : 'add')),
    defaultValues: {
      color: duck?.color ?? ('' as DuckFormValues['color']),
      size: duck?.size ?? ('' as DuckFormValues['size']),
      price: duck?.price.toFixed(2) ?? '',
      quantity: duck ? String(duck.quantity) : '',
    },
  });

  const submit = handleSubmit(async (values) => {
    setFailure(undefined);
    try {
      const { color, size, price, quantity } = values;
      await onSubmit(values, keyFor(JSON.stringify([color, size, Number(price), Number(quantity)])));
    } catch (error) {
      setFailure((error as Error).message);
      if (error instanceof ApiError) {
        error.fieldErrors.forEach(({ field, message }) => {
          if (field === 'color' || field === 'size' || field === 'price' || field === 'quantity') {
            setError(field, { message });
          }
        });
      }
    }
  });

  const textField = (
    name: keyof DuckFormValues,
    label: string,
    options?: readonly string[],
    readOnly = false,
  ) => (
    <Controller
      name={name}
      control={control}
      render={({ field: { ref, ...field }, fieldState }) => (
        <TextField
          {...field}
          inputRef={ref}
          label={label}
          select={options !== undefined}
          error={!!fieldState.error}
          helperText={fieldState.error?.message ?? (readOnly ? 'Cannot be changed' : ' ')}
          slotProps={{
            // A read-only field must not look like a dropdown that can be opened.
            select: readOnly ? { readOnly, IconComponent: () => null } : undefined,
            htmlInput: options ? undefined : { inputMode: name === 'price' ? 'decimal' : 'numeric' },
          }}
          sx={readOnly ? { '& .MuiInputBase-root': { bgcolor: 'action.hover' } } : undefined}
          fullWidth
        >
          {options?.map((option) => (
            <MenuItem key={option} value={option}>
              {option}
            </MenuItem>
          ))}
        </TextField>
      )}
    />
  );

  return (
    <Dialog open onClose={formState.isSubmitting ? undefined : onClose} fullWidth maxWidth="xs">
      <form onSubmit={submit} noValidate>
        <DialogTitle>{editing ? `Edit duck ${duck.id}` : 'Add duck'}</DialogTitle>
        <DialogContent>
          <Stack spacing={1} sx={{ pt: 1 }}>
            {failure && <Alert severity="error">{failure}</Alert>}
            {textField('color', 'Color', COLORS, editing)}
            {textField('size', 'Size', SIZES, editing)}
            {textField('price', 'Price (USD)')}
            {textField('quantity', 'Quantity')}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose} disabled={formState.isSubmitting}>
            Cancel
          </Button>
          {/* Disabled while saving, so one click is one request. */}
          <Button type="submit" variant="contained" disabled={formState.isSubmitting}>
            {formState.isSubmitting ? 'Saving…' : 'Save'}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  );
}
