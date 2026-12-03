import { CssBaseline, Container, Box } from '@mui/material';
import { Outlet } from 'react-router-dom';
import Header from '../components/Header';

export default function MainLayout() {

    return (
        <>
            <CssBaseline />

            <Header />

            <Container maxWidth="lg" sx={{ py: 4 }}>

                <Box component="main">
                    <Outlet />
                </Box>

            </Container>
        </>
    );
}