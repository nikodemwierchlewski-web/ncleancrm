let currentImages = [];
let currentImageIndex = 0;
function navLinkChoice() {
  const timeOut = setTimeout(navCloseClick, 500);
}
function navCloseClick() {
  let offCanvaNavbarButtonClose = document.getElementById("navbarOffcanvaCloseButton");
  offCanvaNavbarButtonClose.click();
}
function openModalWithImage(index) {
    currentImageIndex = index;
    const myModal = new bootstrap.Modal(document.getElementById("myModal"));
    renderSlide();
    myModal.show();
};
function renderSlide() {
    const thumb = currentImages[currentImageIndex];
    if (!thumb) return;
    const image = new Image();
    image.className = "d-block w-100 animate__animated animate__fadeIn";
    image.style.cssText = "max-height: 80vh; object-fit: contain;";
    image.alt = thumb.alt;
    image.src = thumb.dataset.full;
    document.getElementById("modalDynamicContent").replaceChildren(image);
    document.querySelector(".numberText").innerText = `${currentImageIndex + 1} / ${currentImages.length}`;
};
function changeSlide(direction) {
    currentImageIndex += direction;
    if (currentImageIndex >= currentImages.length) currentImageIndex = 0;
    if (currentImageIndex < 0) currentImageIndex = currentImages.length - 1;
    renderSlide();
};
function fillImagesArray() {
    currentImages = [...document.querySelectorAll(".gallery-thumb-wrapper img")];
};
document.addEventListener("DOMContentLoaded", function () {
  let navOffcanvas = document.getElementById("offcanvasExample");
  let bsNavOffcanvas = new bootstrap.Offcanvas(navOffcanvas);
  fillImagesArray();

  document.getElementById("openNavOffcanvas").addEventListener("click", function(e) {
    e.preventDefault();
    e.stopPropagation();
    bsNavOffcanvas.toggle();
  });

});