import { Component } from "react";
import type { ReactNode } from "react";

interface Props {
  children: ReactNode;
  onRetry: () => void;
}

export default class NotificationErrorBoundary extends Component<Props> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    if (!this.state.failed) return this.props.children;

    return (
      <div className="notification-error">
        <p className="panel-note" role="alert">Không thể tải danh sách thông báo.</p>
        <button className="button button-small" type="button" onClick={() => {
          this.props.onRetry();
          this.setState({ failed: false });
        }}>
          Thử tải lại
        </button>
      </div>
    );
  }
}
