import { CssBaseline, ThemeProvider, createTheme } from '@mui/material';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { DuckWarehousePage } from './features/warehouse/DuckWarehousePage';

const theme = createTheme({
  palette: { primary: { main: '#8a4b00' }, background: { default: '#faf9f6' } },
  shape: { borderRadius: 8 },
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <DuckWarehousePage />
    </ThemeProvider>
  </StrictMode>,
);
