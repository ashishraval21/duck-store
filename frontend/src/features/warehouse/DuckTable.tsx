import {
  Button,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TableSortLabel,
} from '@mui/material';
import type { Duck, SortDirection } from '../../api/ducks';

interface DuckTableProps {
  ducks: Duck[];
  direction: SortDirection;
  onToggleSort: () => void;
  onEdit: (duck: Duck) => void;
  onDelete: (duck: Duck) => void;
}

/** The listing. Purely presentational: sorting is done by the server across all pages. */
export function DuckTable({ ducks, direction, onToggleSort, onEdit, onDelete }: DuckTableProps) {
  return (
    <TableContainer>
      <Table
        aria-label="Ducks in stock"
        // Tighter cells on phones, so that all six columns fit without sideways scrolling.
        sx={{ '& .MuiTableCell-root': { px: { xs: 0.5, sm: 2 }, fontSize: { xs: '0.75rem', sm: '0.875rem' } } }}
      >
        <TableHead>
          <TableRow>
            <TableCell>ID</TableCell>
            <TableCell>Color</TableCell>
            <TableCell>Size</TableCell>
            <TableCell align="right">Price</TableCell>
            <TableCell align="right" sortDirection={direction}>
              <TableSortLabel active direction={direction} onClick={onToggleSort}>
                Quantity
              </TableSortLabel>
            </TableCell>
            <TableCell align="right">Actions</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {ducks.map((duck) => (
            <TableRow key={duck.id} hover>
              <TableCell>{duck.id}</TableCell>
              <TableCell>{duck.color}</TableCell>
              <TableCell>{duck.size}</TableCell>
              <TableCell align="right">{duck.price.toFixed(2)} USD</TableCell>
              <TableCell align="right">{duck.quantity}</TableCell>
              <TableCell align="right">
                <Stack
                  direction={{ xs: 'column', sm: 'row' }}
                  spacing={{ xs: 0, sm: 1 }}
                  sx={{ justifyContent: 'flex-end', alignItems: 'flex-end', '& button': { minWidth: 0 } }}
                >
                  <Button size="small" onClick={() => onEdit(duck)} aria-label={`Edit duck ${duck.id}`}>
                    Edit
                  </Button>
                  <Button
                    size="small"
                    color="error"
                    onClick={() => onDelete(duck)}
                    aria-label={`Delete duck ${duck.id}`}
                  >
                    Delete
                  </Button>
                </Stack>
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
