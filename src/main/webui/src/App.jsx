import { Route, Routes } from 'react-router-dom'
import { Gallery } from './Gallery.jsx'
import { Detail } from './Detail.jsx'

export function App() {
  return (
    <div className="room">
      <div className="sheet">
        <Routes>
          <Route path="/" element={<Gallery />} />
          <Route path="/ficha/:cid" element={<Detail />} />
        </Routes>
      </div>
    </div>
  )
}
