import {
  closestCenter,
  DndContext,
  type DragEndEvent,
  KeyboardSensor,
  PointerSensor,
  type UniqueIdentifier,
  useSensor,
  useSensors,
} from '@dnd-kit/core';
import {
  rectSortingStrategy,
  SortableContext,
  sortableKeyboardCoordinates,
  useSortable,
} from '@dnd-kit/sortable';
import { CSS } from '@dnd-kit/utilities';
import { useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, ArrowRight, GripVertical, Trash2, Upload } from 'lucide-react';
import { type FormEvent, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError } from '@/shared/api/api-error';
import { fieldErrorKey, fieldViolations } from '@/shared/api/field-errors';
import {
  getAdminGetProductQueryKey,
  getAdminListProductsQueryKey,
  useAdminDeleteImage,
  useAdminReorderImages,
  useAdminUpdateImage,
  useAdminUploadImage,
} from '@/shared/api/generated/endpoints/admin-catalog/admin-catalog';
import type { AdminImageResponse, AdminProductResponse } from '@/shared/api/generated/model';
import { useFailureMessage } from '@/shared/api/use-failure-message';
import { mediaUrl } from '@/shared/lib/media-url';
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/shared/ui/alert-dialog';
import { Badge } from '@/shared/ui/badge';
import { Button } from '@/shared/ui/button';
import { FormField } from '@/shared/ui/form-field';
import { Input } from '@/shared/ui/input';
import { imageFileProblem, MAX_IMAGES, moveItem } from '../lib/images';
import { updateCachedProduct } from '../lib/variants';
import { ErrorNotice, SuccessNotice } from '@/shared/ui/notice';

const ALT_TEXT_MAX = 200;

const byOrder = (images: readonly AdminImageResponse[]) =>
  [...images].sort((a, b) => a.sortOrder - b.sortOrder);

/**
 * The images of a saved product (spec F2 §3 "Görsel", §6): upload, alt text, delete and order.
 * The first image is the cover. The order changes by drag and drop, with the keyboard too, or by
 * the arrow buttons; every change sends the full list of ids.
 */
export function ImageManager({ product }: { product: AdminProductResponse }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const reorderImages = useAdminReorderImages();
  const deleteImage = useAdminDeleteImage();
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  /** The order shown while PUT .../order is on its way. */
  const [pendingOrder, setPendingOrder] = useState<string[] | null>(null);
  const [deleting, setDeleting] = useState<AdminImageResponse | null>(null);

  const saved = byOrder(product.images);
  const images = pendingOrder
    ? pendingOrder
        .map((id) => saved.find((image) => image.id === id))
        .filter((image): image is AdminImageResponse => image !== undefined)
    : saved;
  const ids = images.map((image) => image.id);
  const position = (id: UniqueIdentifier) => ids.indexOf(String(id)) + 1;

  const report = (message: string | null, failure: string | null) => {
    setNotice(message);
    setError(failure);
  };

  const reorder = async (imageIds: string[]) => {
    report(null, null);
    setPendingOrder(imageIds);
    try {
      const ordered = await reorderImages.mutateAsync({
        productId: product.id,
        data: { imageIds },
      });
      updateCachedProduct(queryClient, product.id, (old) => ({ ...old, images: ordered }));
      report(t('adminCatalog.images.reordered'), null);
      await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
      setPendingOrder(null);
    } catch (failure) {
      setPendingOrder(null);
      report(null, orderFailureMessage(failure));
      // 400 IMAGE_ORDER_MISMATCH / VALIDATION_FAILED: the images changed meanwhile (another admin
      // added or deleted one). Read them again so the next attempt sends the current list.
      void queryClient.invalidateQueries({ queryKey: getAdminGetProductQueryKey(product.id) });
    }
  };

  /** A code with its own text (e.g. IMAGE_ORDER_MISMATCH) wins over the generic one. */
  const orderFailureMessage = (failure: unknown) => {
    const codes = [
      failure instanceof ApiError ? failure.code : undefined,
      ...fieldViolations(failure).map((violation) => violation.code),
    ];
    const specific = codes.find(
      (code) => code !== undefined && fieldErrorKey(code) !== 'validation.INVALID',
    );
    return specific ? t(fieldErrorKey(specific)) : failureMessage(failure);
  };

  const move = (from: number, to: number) => {
    if (to < 0 || to >= ids.length || reorderImages.isPending) {
      return;
    }
    void reorder(moveItem(ids, from, to));
  };

  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (over && active.id !== over.id) {
      move(position(active.id) - 1, position(over.id) - 1);
    }
  };

  const remove = async (image: AdminImageResponse) => {
    report(null, null);
    try {
      await deleteImage.mutateAsync({ id: image.id });
      updateCachedProduct(queryClient, product.id, (old) => ({
        ...old,
        images: old.images.filter((candidate) => candidate.id !== image.id),
      }));
      report(t('adminCatalog.images.deleted'), null);
      await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
    } catch (failure) {
      report(null, failureMessage(failure));
    }
  };

  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 4 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  );

  return (
    <div className="flex flex-col gap-5">
      <p className="text-body text-muted-foreground">{t('adminCatalog.images.lead')}</p>
      {notice && <SuccessNotice>{notice}</SuccessNotice>}
      {error && <ErrorNotice>{error}</ErrorNotice>}

      <UploadForm
        product={product}
        full={product.images.length >= MAX_IMAGES}
        onDone={(message, failure) => report(message, failure)}
      />

      {images.length === 0 ? (
        <p className="rounded-card border border-dashed border-line bg-paper p-5 text-body text-muted-foreground">
          {t('adminCatalog.images.empty')}
        </p>
      ) : (
        <DndContext
          sensors={sensors}
          collisionDetection={closestCenter}
          onDragEnd={onDragEnd}
          accessibility={{
            screenReaderInstructions: { draggable: t('adminCatalog.images.dnd.instructions') },
            announcements: {
              onDragStart: ({ active }) =>
                t('adminCatalog.images.dnd.picked', { position: position(active.id) }),
              onDragOver: ({ over }) =>
                over
                  ? t('adminCatalog.images.dnd.over', { position: position(over.id) })
                  : undefined,
              onDragEnd: ({ over }) =>
                over
                  ? t('adminCatalog.images.dnd.dropped', { position: position(over.id) })
                  : t('adminCatalog.images.dnd.cancelled'),
              onDragCancel: () => t('adminCatalog.images.dnd.cancelled'),
            },
          }}
        >
          <SortableContext items={ids} strategy={rectSortingStrategy}>
            <ol
              aria-label={t('adminCatalog.images.list')}
              className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3"
            >
              {images.map((image, index) => (
                <SortableImage
                  key={image.id}
                  image={image}
                  index={index}
                  count={images.length}
                  busy={reorderImages.isPending}
                  onMove={move}
                  onDelete={() => setDeleting(image)}
                  onAltSaved={(message, failure) => report(message, failure)}
                  productId={product.id}
                />
              ))}
            </ol>
          </SortableContext>
        </DndContext>
      )}

      <AlertDialog open={deleting !== null} onOpenChange={(open) => !open && setDeleting(null)}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{t('adminCatalog.images.deleteTitle')}</AlertDialogTitle>
            <AlertDialogDescription>{t('adminCatalog.images.deleteText')}</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>{t('adminCatalog.cancel')}</AlertDialogCancel>
            <AlertDialogAction
              variant="danger"
              onClick={() => {
                const image = deleting;
                setDeleting(null);
                if (image) {
                  void remove(image);
                }
              }}
            >
              {t('adminCatalog.images.deleteConfirm')}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}

function UploadForm({
  product,
  full,
  onDone,
}: {
  product: AdminProductResponse;
  full: boolean;
  onDone: (notice: string | null, error: string | null) => void;
}) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const uploadImage = useAdminUploadImage();
  const fileInput = useRef<HTMLInputElement>(null);
  const [fileError, setFileError] = useState<string | null>(null);
  const limitId = useId();

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = event.currentTarget;
    setFileError(null);
    onDone(null, null);
    const file = fileInput.current?.files?.[0];
    if (!file) {
      setFileError(t('validation.NotNull'));
      return;
    }
    const problem = imageFileProblem(file);
    if (problem) {
      setFileError(t(`errors.${problem}`));
      return;
    }
    const altText = new FormData(form).get('altText');
    try {
      const image = await uploadImage.mutateAsync({
        productId: product.id,
        data: {
          file,
          ...(typeof altText === 'string' && altText.trim() !== ''
            ? { altText: altText.trim() }
            : {}),
        },
      });
      updateCachedProduct(queryClient, product.id, (old) => ({
        ...old,
        images: [...old.images, image],
      }));
      form.reset();
      onDone(t('adminCatalog.images.uploaded'), null);
      await queryClient.invalidateQueries({ queryKey: getAdminListProductsQueryKey() });
    } catch (failure) {
      onDone(null, failureMessage(failure));
    }
  };

  const disabled = full || uploadImage.isPending;

  return (
    <form
      className="flex flex-col gap-4 rounded-card border border-line bg-paper p-4 md:p-5"
      noValidate
      onSubmit={(event) => void onSubmit(event)}
      aria-describedby={full ? limitId : undefined}
    >
      {full && (
        <p id={limitId} className="text-sm font-semibold text-ink">
          {t('adminCatalog.images.limitReached')}
        </p>
      )}
      <div className="grid gap-4 md:grid-cols-2">
        <FormField
          label={t('adminCatalog.images.file')}
          hint={t('adminCatalog.images.fileHint')}
          error={fileError}
        >
          {(control) => (
            <Input
              {...control}
              ref={fileInput}
              type="file"
              name="file"
              accept="image/jpeg,image/png,image/webp"
              disabled={disabled}
              className="py-2.5 file:mr-3 file:rounded-[8px] file:border-0 file:bg-cream file:px-3 file:py-1 file:font-semibold file:text-ink"
              onChange={() => setFileError(null)}
            />
          )}
        </FormField>
        <FormField
          label={t('adminCatalog.images.altText')}
          hint={t('adminCatalog.images.altTextHint')}
        >
          {(control) => (
            <Input {...control} name="altText" maxLength={ALT_TEXT_MAX} disabled={disabled} />
          )}
        </FormField>
      </div>
      <Button type="submit" className="self-start" disabled={disabled}>
        <Upload aria-hidden="true" data-icon="inline-start" />
        {uploadImage.isPending
          ? t('adminCatalog.images.uploading')
          : t('adminCatalog.images.upload')}
      </Button>
    </form>
  );
}

function SortableImage({
  image,
  index,
  count,
  busy,
  onMove,
  onDelete,
  onAltSaved,
  productId,
}: {
  image: AdminImageResponse;
  index: number;
  count: number;
  busy: boolean;
  onMove: (from: number, to: number) => void;
  onDelete: () => void;
  onAltSaved: (notice: string | null, error: string | null) => void;
  productId: string;
}) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const failureMessage = useFailureMessage();
  const updateImage = useAdminUpdateImage();
  const {
    attributes,
    listeners,
    setNodeRef,
    setActivatorNodeRef,
    transform,
    transition,
    isDragging,
  } = useSortable({ id: image.id, disabled: busy });
  const position = index + 1;
  const src = mediaUrl(image.url);

  const saveAlt = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const value = new FormData(event.currentTarget).get('altText');
    const altText = typeof value === 'string' ? value.trim() : '';
    onAltSaved(null, null);
    try {
      const updated = await updateImage.mutateAsync({
        id: image.id,
        data: altText === '' ? {} : { altText },
      });
      updateCachedProduct(queryClient, productId, (old) => ({
        ...old,
        images: old.images.map((candidate) => (candidate.id === updated.id ? updated : candidate)),
      }));
      onAltSaved(t('adminCatalog.images.altSaved'), null);
    } catch (failure) {
      onAltSaved(null, failureMessage(failure));
    }
  };

  return (
    <li
      ref={setNodeRef}
      style={{ transform: CSS.Transform.toString(transform), transition }}
      aria-label={t('adminCatalog.images.position', { position })}
      className={`flex flex-col gap-3 rounded-card border border-line bg-surface p-3 ${isDragging ? 'z-10 shadow-lg' : ''}`}
    >
      <div className="relative">
        {src && (
          <img
            src={src}
            alt={image.altText ?? ''}
            className="aspect-square w-full rounded-[16px] border border-line bg-paper object-cover"
          />
        )}
        <div className="absolute top-2 left-2 flex gap-1">
          <Badge variant="secondary">{position}</Badge>
          {index === 0 && <Badge>{t('adminCatalog.images.cover')}</Badge>}
        </div>
      </div>
      <div className="flex flex-wrap items-center gap-1">
        <Button
          ref={setActivatorNodeRef}
          type="button"
          variant="ghost"
          size="icon"
          className="cursor-grab touch-none"
          aria-label={t('adminCatalog.images.dragHandle', { position })}
          {...attributes}
          {...listeners}
        >
          <GripVertical aria-hidden="true" />
        </Button>
        <Button
          type="button"
          variant="ghost"
          size="icon"
          disabled={busy || index === 0}
          aria-label={t('adminCatalog.images.moveUp', { position })}
          onClick={() => onMove(index, index - 1)}
        >
          <ArrowLeft aria-hidden="true" />
        </Button>
        <Button
          type="button"
          variant="ghost"
          size="icon"
          disabled={busy || index === count - 1}
          aria-label={t('adminCatalog.images.moveDown', { position })}
          onClick={() => onMove(index, index + 1)}
        >
          <ArrowRight aria-hidden="true" />
        </Button>
        <Button
          type="button"
          variant="ghost"
          size="icon"
          className="ml-auto text-danger"
          aria-label={t('adminCatalog.images.delete', { position })}
          onClick={onDelete}
        >
          <Trash2 aria-hidden="true" />
        </Button>
      </div>
      <form className="flex flex-col gap-2" noValidate onSubmit={(event) => void saveAlt(event)}>
        <FormField label={t('adminCatalog.images.altText')}>
          {(control) => (
            <Input
              {...control}
              key={image.altText ?? ''}
              name="altText"
              defaultValue={image.altText ?? ''}
              maxLength={ALT_TEXT_MAX}
            />
          )}
        </FormField>
        <Button
          type="submit"
          variant="outline"
          className="self-start"
          disabled={updateImage.isPending}
        >
          {t('adminCatalog.images.saveAlt')}
        </Button>
      </form>
    </li>
  );
}
