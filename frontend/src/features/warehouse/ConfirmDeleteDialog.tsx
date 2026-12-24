import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
} from '@mui/material';
import { useState } from 'react';
import type { Duck } from '../../api/ducks';

interface ConfirmDeleteDialogProps {
  duck: Duck;
  onConfirm: () => Promise<void>;
  onCancel: () => void;
}

/** Confirmation required before a deletion. The buttons lock while the request runs. */
export function ConfirmDeleteDialog({ duck, onConfirm, onCancel }: ConfirmDeleteDialogProps) {
  const [busy, setBusy] = useState(false);

  const confirm = async () => {
    setBusy(true);
    try {
      await onConfirm();
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onClose={busy ? undefined : onCancel}>
      <DialogTitle>Delete duck {duck.id}?</DialogTitle>
      <DialogContent>
        <DialogContentText>
          {duck.color} {duck.size} at {duck.price.toFixed(2)} USD, {duck.quantity} in stock, will be
          removed from the warehouse listing.
        </DialogContentText>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCancel} disabled={busy}>
          Cancel
        </Button>
        <Button color="error" variant="contained" onClick={confirm} disabled={busy}>
          Delete
        </Button>
      </DialogActions>
    </Dialog>
  );
}
