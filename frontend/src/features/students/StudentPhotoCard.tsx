import { removeStudentPhoto, uploadStudentPhoto } from '@/api/endpoints/students'
import type { StudentDetail } from '@/api/types'
import { PhotoCard } from '@/components/data/PhotoCard'

/** The student's photo, with upload and remove for those who may edit. */
export function StudentPhotoCard({ student, canEdit }: { student: StudentDetail; canEdit: boolean }) {
  return (
    <PhotoCard
      name={student.fullName}
      firstName={student.firstName}
      photoUrl={student.photoUrl}
      canEdit={canEdit}
      inputId="student-photo-file"
      upload={(file) => uploadStudentPhoto(student.id, file)}
      remove={() => removeStudentPhoto(student.id)}
      invalidate={['students']}
    />
  )
}
