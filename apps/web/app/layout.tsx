import type { Metadata, Viewport } from 'next';
import Script from 'next/script';
import './globals.css';
import './refined.css';
import './premium.css';
export const metadata: Metadata = {title:'StudyGrid · 나의 집중을 그리다',description:'5분으로 쌓아가는 나만의 공부 기록',manifest:'/manifest.webmanifest',icons:{apple:'/icon-192.png'},appleWebApp:{capable:true,title:'StudyGrid',statusBarStyle:'black'}};
export const viewport: Viewport = {width:'device-width',initialScale:1,themeColor:'#000000',viewportFit:'cover'};
export default function Layout({children}:{children:React.ReactNode}) {return <html lang="ko"><body>{children}<Script src="https://accounts.google.com/gsi/client" strategy="afterInteractive"/></body></html>}

import './dock.css';
import './studio.css';
