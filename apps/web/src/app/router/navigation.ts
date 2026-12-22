import {
  BriefcaseBusiness,
  ClipboardList,
  FileText,
  LayoutDashboard,
  MessagesSquare,
  UserRound,
} from 'lucide-react'

export const navigation = [
  { title: 'Dashboard', path: '/dashboard', icon: LayoutDashboard },
  { title: 'Discover Jobs', path: '/jobs', icon: BriefcaseBusiness },
  { title: 'My Applications', path: '/applications', icon: ClipboardList },
  { title: 'Resume Library', path: '/resumes', icon: FileText },
  { title: 'Career Profile', path: '/profile', icon: UserRound },
  {
    title: 'Interview Preparation',
    path: '/interview-prep',
    icon: MessagesSquare,
  },
] as const
