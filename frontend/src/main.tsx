import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@fontsource/lilita-one/latin-400.css'
import '@fontsource-variable/rubik'
import './themes/festa.css'
import './themes/notte.css'
import { readTheme } from './ui/Controls'
import './base.css'
import { App } from './App'

document.documentElement.dataset.theme = readTheme()
createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>)
