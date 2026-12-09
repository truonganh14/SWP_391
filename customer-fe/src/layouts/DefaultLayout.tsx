import { type JSX } from "react";

interface DefaultLayoutProps {
  children: JSX.Element;
}

export default function DefaultLayout({ children }: DefaultLayoutProps) {
  return <section>{children}</section>;
}
