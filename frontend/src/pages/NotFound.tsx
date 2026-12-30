import { Go, useTitle } from '../components/ui';

export default function NotFound({ title = 'That is not on our shelves' }: { title?: string }) {
  useTitle('Not found');
  return (
    <main className="none big">
      <h1>{title}</h1>
      <p>
        <Go to="/shop" className="btn">
          Shop groceries
        </Go>
      </p>
    </main>
  );
}
