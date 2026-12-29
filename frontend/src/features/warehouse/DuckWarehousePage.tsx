import {
  Alert,
  Box,
  Button,
  Container,
  LinearProgress,
  Paper,
  Snackbar,
  TablePagination,
  Typography,
} from '@mui/material';
import { useEffect, useState } from 'react';
import { ApiError } from '../../api/client';
import { addDuck, deleteDuck, updateDuck, type Duck, type SortDirection } from '../../api/ducks';
import { ConfirmDeleteDialog } from './ConfirmDeleteDialog';
import { DuckFormDialog } from './DuckFormDialog';
import { DuckTable } from './DuckTable';
import type { DuckFormValues } from './duckSchema';
import { useDucks } from './useDucks';

interface Notice {
  severity: 'success' | 'error';
  message: string;
}

/** `'add'` opens an empty form, a duck opens it for editing. */
type FormTarget = 'add' | Duck | undefined;

/** Errors meaning the row on screen is out of date: reload instead of letting the user retry. */
const OUTDATED = ['STALE_VERSION', 'DUCK_NOT_FOUND'];

export function DuckWarehousePage() {
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const [direction, setDirection] = useState<SortDirection>('asc');
  const { data, error, loading, refresh } = useDucks(page, pageSize, direction);
  const [formTarget, setFormTarget] = useState<FormTarget>();
  const [deleting, setDeleting] = useState<Duck>();
  const [notice, setNotice] = useState<Notice>();

  // Deleting the last row of the last page would otherwise leave an empty page.
  useEffect(() => {
    if (data && data.page === page && page > 0 && data.content.length === 0) {
      setPage(page - 1);
    }
  }, [data, page]);

  const save = async ({ color, size, price, quantity }: DuckFormValues, idempotencyKey: string) => {
    const amounts = { price: Number(price), quantity: Number(quantity) };
    try {
      if (formTarget === 'add') {
        const { duck, created } = await addDuck({ color, size, ...amounts }, idempotencyKey);
        setNotice({
          severity: 'success',
          message: created
            ? `Duck ${duck.id} added`
            : `Stock added to duck ${duck.id}, now ${duck.quantity}`,
        });
      } else if (formTarget) {
        await updateDuck(formTarget.id, { ...amounts, version: formTarget.version });
        setNotice({ severity: 'success', message: `Duck ${formTarget.id} updated` });
      }
    } catch (failure) {
      if (!(failure instanceof ApiError && OUTDATED.includes(failure.code))) throw failure;
      setNotice({ severity: 'error', message: failure.message });
    }
    setFormTarget(undefined);
    refresh();
  };

  const remove = async () => {
    if (!deleting) return;
    try {
      await deleteDuck(deleting.id, deleting.version);
      setNotice({ severity: 'success', message: `Duck ${deleting.id} deleted` });
    } catch (failure) {
      setNotice({ severity: 'error', message: (failure as Error).message });
    }
    setDeleting(undefined);
    refresh();
  };

  return (
    <Container component="main" maxWidth="md" sx={{ py: 4 }}>
      <Typography variant="h4" component="h1" gutterBottom>
        Duck Warehouse
      </Typography>
      <Button variant="contained" onClick={() => setFormTarget('add')} sx={{ mb: 2 }}>
        Add duck
      </Button>

      {error && (
        <Alert
          severity="error"
          sx={{ mb: 2 }}
          action={
            <Button color="inherit" size="small" onClick={refresh}>
              Retry
            </Button>
          }
        >
          {error}
        </Alert>
      )}

      <Paper variant="outlined">
        <Box sx={{ height: 4 }}>{loading && <LinearProgress aria-label="Loading ducks" />}</Box>
        {data && data.content.length > 0 && (
          <>
            <DuckTable
              ducks={data.content}
              direction={direction}
              onToggleSort={() => {
                setDirection(direction === 'asc' ? 'desc' : 'asc');
                setPage(0);
              }}
              onEdit={setFormTarget}
              onDelete={setDeleting}
            />
            <TablePagination
              component="div"
              sx={{ '& .MuiTablePagination-selectLabel': { display: { xs: 'none', sm: 'block' } } }}
              count={data.totalElements}
              page={data.page}
              rowsPerPage={pageSize}
              rowsPerPageOptions={[10, 25, 50, 100]}
              onPageChange={(_, next) => setPage(next)}
              onRowsPerPageChange={(event) => {
                setPageSize(Number(event.target.value));
                setPage(0);
              }}
            />
          </>
        )}
        {data && data.totalElements === 0 && (
          <Typography color="text.secondary" sx={{ p: 4, textAlign: 'center' }}>
            No ducks in the warehouse yet. Use “Add duck” to create the first one.
          </Typography>
        )}
      </Paper>

      {formTarget && (
        <DuckFormDialog
          duck={formTarget === 'add' ? undefined : formTarget}
          onSubmit={save}
          onClose={() => setFormTarget(undefined)}
        />
      )}
      {deleting && (
        <ConfirmDeleteDialog duck={deleting} onConfirm={remove} onCancel={() => setDeleting(undefined)} />
      )}

      {/* An error stays until it is closed: it may be the only sign that a delete was refused. */}
      <Snackbar
        open={!!notice}
        autoHideDuration={notice?.severity === 'error' ? null : 6000}
        onClose={() => {
          if (notice?.severity !== 'error') setNotice(undefined);
        }}
      >
        {notice && (
          <Alert severity={notice.severity} variant="filled" onClose={() => setNotice(undefined)}>
            {notice.message}
          </Alert>
        )}
      </Snackbar>
    </Container>
  );
}
