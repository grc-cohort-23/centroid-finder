import {
    AppBar,
    Toolbar,
    Typography,
    Box,
    Stack,
    Button,
    Container
} from '@mui/material';

import { NavLink } from 'react-router-dom';

import CenterFocusStrongIcon from '@mui/icons-material/CenterFocusStrong';
import HomeOutlinedIcon from '@mui/icons-material/HomeOutlined';
import VideoLibraryOutlinedIcon from '@mui/icons-material/VideoLibraryOutlined';

export default function Header() {

    const navStyles = {
        color: "#cbd5e1",
        px: 2,
        textTransform: "none",
        borderRadius: 2,

        "&:hover": {
            bgcolor: "rgba(255,255,255,0.08)"
        },

        "&.active": {
            bgcolor: "rgba(255,255,255,0.12)",
            color: "#90caf9"
        }
    };

    return (
        <AppBar
            position="sticky"
            elevation={2}
            sx={{
                bgcolor: "#172334",
                backgroundImage: "none"
            }}
        >
            <Container maxWidth="lg">

                <Toolbar disableGutters sx={{ minHeight: 76, gap: 2 }}>

                    <Stack
                        direction="row"
                        spacing={2}
                        alignItems="center"
                        sx={{ flexGrow: 1 }}
                    >
                        <Box sx={{
                            bgcolor: "rgba(255,255,255,0.1)",
                            p: 1.2,
                            borderRadius: 2,
                            display: "flex"
                        }}>
                            <CenterFocusStrongIcon
                                sx={{ color: "#90caf9", fontSize: 30 }}
                            />
                        </Box>

                        <Box>
                            <Typography variant="h6" fontWeight={600}>
                                Centroid Finder
                            </Typography>

                            <Typography
                                variant="caption"
                                sx={{ color: "#a9b9cc" }}
                            >
                                Video Processing Tool
                            </Typography>
                        </Box>
                    </Stack>

                    <Stack direction="row" spacing={1}>

                        <Button
                            component={NavLink}
                            to="/"
                            end
                            startIcon={<HomeOutlinedIcon />}
                            sx={navStyles}
                        >
                            Home
                        </Button>

                        <Button
                            component={NavLink}
                            to="/videos"
                            startIcon={<VideoLibraryOutlinedIcon />}
                            sx={navStyles}
                        >
                            Videos
                        </Button>

                    </Stack>

                </Toolbar>

            </Container>
        </AppBar>
    );
}